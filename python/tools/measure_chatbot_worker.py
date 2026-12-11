"""Isolated synthetic worker timing. No HTTP, DB, training or production timeout changes.

Run twice with opt-in stderr markers, then once without markers as a control.
Every child uses the production executable, argv, cwd, input contract and env allowlist.
Only the diagnostic child gets ERP_WORKER_TIMING=1 and a finite 15s upper bound.
"""
import argparse
import json
import os
from pathlib import Path
import subprocess
import sys
import time


def measure(python, root, diagnostic):
    allowed = {"SYSTEMROOT", "WINDIR", "PATH", "TEMP", "TMP", "USERPROFILE", "APPDATA", "LOCALAPPDATA"}
    env = {key: value for key, value in os.environ.items() if key.upper() in allowed}
    env.update(PYTHONDONTWRITEBYTECODE="1", PYTHONUTF8="1")
    if diagnostic:
        env["ERP_WORKER_TIMING"] = "1"
    request = {"requestId": "11111111-1111-4111-8111-111111111111", "dataset": "SYN-full-009a46312bca",
               "businessDate": "2026-12-11", "candidateVersion": "22222222-2222-4222-8222-222222222222",
               "organizations": [{"id": "SALES_T1", "name": "영업 가상 팀1"}],
               "messages": ["2025년 12월 31일 영업 가상 팀1 직원 수는?"]}
    started = time.perf_counter_ns()
    child = subprocess.Popen([str(python), "-B", str(root / "erp_interpret.py")], cwd=root, env=env,
                             stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    spawned = time.perf_counter_ns()
    try:
        stdout, stderr = child.communicate(json.dumps(request, ensure_ascii=True).encode(), timeout=15)
    except subprocess.TimeoutExpired:
        child.kill()
        child.communicate()
        raise RuntimeError("Isolated diagnostic exceeded 15s; child terminated") from None
    finished = time.perf_counter_ns()
    if child.returncode or len(stdout) > 65_536 or len(stderr) > 65_536:
        raise RuntimeError("Worker failed or exceeded diagnostic output limit; payload hidden")
    output = json.loads(stdout)
    if output.get("gate_allowed") is not False or output.get("intent") != "EMP_COUNT":
        raise RuntimeError("Unexpected synthetic interpretation")
    markers = [json.loads(line) for line in stderr.decode("utf-8").splitlines() if line.startswith('{"worker_timing":')]
    if diagnostic and not {"entry", "model_load_total", "nlu_dialogue", "stdout_flush"}.issubset({m["worker_timing"] for m in markers}):
        raise RuntimeError("Missing diagnostic stages")
    if not diagnostic and markers:
        raise RuntimeError("Diagnostics unexpectedly enabled in control")
    stages = {m["worker_timing"]: m["elapsed_ms"] for m in markers}
    if markers:
        stages["startup_to_entry"] = round((markers[0]["at_ns"] - started) / 1e6, 3)
        stages["exit_and_collection"] = round((finished - markers[-1]["at_ns"]) / 1e6, 3)
        stages["model_validation_and_deserialization"] = round(stages["model_load_total"] - sum(v for k, v in stages.items() if k.startswith("import:")), 3)
    stages["spawn_call"] = round((spawned - started) / 1e6, 3)
    stages["total"] = round((finished - started) / 1e6, 3)
    return {"diagnostic": diagnostic, "stages_ms": stages, "stdout_json": output, "returncode": child.returncode}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--python", type=Path, required=True)
    parser.add_argument("--root", type=Path, required=True)
    args = parser.parse_args()
    root, python = args.root.resolve(strict=True), args.python.resolve(strict=True)
    if not python.is_file() or not (root / "erp_interpret.py").is_file():
        raise RuntimeError("Trusted worker paths unavailable")
    results = []
    for index, diagnostic in enumerate((True, True, False), 1):
        result = measure(python, root, diagnostic)
        results.append(result)
        # No original input, model response or environment values in diagnostic output.
        print(json.dumps({"run": index, "diagnostic": diagnostic, "stages_ms": result["stages_ms"],
                          "returncode": result["returncode"]}), file=sys.stderr, flush=True)
    if not all(r["stdout_json"] == results[0]["stdout_json"] for r in results):
        raise RuntimeError("Diagnostic/control stdout JSON differs")
    print("PASS synthetic worker runs=3; stdout JSON identical; gate=false; production timeout unchanged")


if __name__ == "__main__":
    main()
