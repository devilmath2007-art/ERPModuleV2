import os
from pathlib import Path
import threading
import time
import sys
import uvicorn


def main():
    # Project tooling starts this process with an allowlisted environment.
    if any(os.environ.get(key) for key in ("DB_URL", "DB_USERNAME", "DB_PASSWORD", "OPENAI_API_KEY")):
        raise SystemExit("FAIL Python must run with the restricted project environment")
    if len(os.environ.get("INTERNAL_API_KEY", "")) < 32:
        raise SystemExit("FAIL INTERNAL_API_KEY missing or too short (value hidden)")
    try:
        port = int(os.environ.get("FASTAPI_PORT", "8000"))
        if not 1 <= port <= 65535:
            raise ValueError()
    except ValueError:
        raise SystemExit("FAIL Invalid FASTAPI_PORT (value hidden)")
    directory = Path(os.environ["ERP_PYTHON_RUNTIME_DIRECTORY"])
    run_id = os.environ["ERP_PYTHON_RUNTIME_ID"]
    if sys.argv[1:] != ['--run-id', run_id]:
        raise SystemExit('FAIL Managed Python run identity mismatch')
    sys.stdout = (directory / 'stdout.log').open('a', encoding='utf-8', buffering=1)
    sys.stderr = (directory / 'stderr.log').open('a', encoding='utf-8', buffering=1)
    server = uvicorn.Server(uvicorn.Config("app.main:app", host="127.0.0.1", port=port,
                            log_level="warning", access_log=False, timeout_graceful_shutdown=5))

    def control():
        ready = False
        while not server.should_exit:
            if server.started and not ready:
                (directory / "ready").write_text(run_id, encoding="utf-8")
                ready = True
            request = directory / "stop"
            if request.exists() and request.read_text(encoding="utf-8") == run_id:
                server.should_exit = True
                return
            time.sleep(0.1)

    threading.Thread(target=control, name="erp-python-stop", daemon=True).start()
    server.run()


if __name__ == "__main__":
    main()
