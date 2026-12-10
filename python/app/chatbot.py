"""Internal interpretation only; no Oracle, session cookies, staff or counts."""
import json
import os
from pathlib import Path
import subprocess
from typing import Annotated

from fastapi import HTTPException
from pydantic import BaseModel, ConfigDict, Field


class Organization(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)
    id: str = Field(pattern=r"^[A-Za-z0-9_.:-]{1,64}$")
    name: str = Field(min_length=1, max_length=200)


class InterpretRequest(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)
    requestId: str = Field(pattern=r"^[0-9a-f-]{36}$")
    dataset: str = Field(pattern=r"^[A-Za-z0-9_.:-]{1,64}$")
    businessDate: str = Field(pattern=r"^\d{4}-\d{2}-\d{2}$")
    candidateVersion: str = Field(pattern=r"^[0-9a-f-]{36}$")
    organizations: list[Organization] = Field(min_length=1, max_length=500)
    messages: list[Annotated[str, Field(min_length=1, max_length=1000)]] = Field(min_length=1, max_length=16)


def interpret(value: InterpretRequest):
    try:
        root = Path(os.environ["ERP_CHATBOT_RESEARCH_ROOT"]).resolve(strict=True)
        python = Path(os.environ["ERP_CHATBOT_PYTHON"]).resolve(strict=True)
        script = root / "erp_interpret.py"
        if not script.is_file() or script.resolve().parent != root or not python.is_file():
            raise ValueError("Trusted local worker unavailable")
        raw = value.model_dump_json().encode("utf-8")
        if len(raw) > 65_536:
            raise ValueError("Input limit")
        env = {key: val for key, val in os.environ.items() if key.upper() in
               {"SYSTEMROOT", "WINDIR", "PATH", "TEMP", "TMP", "USERPROFILE", "APPDATA", "LOCALAPPDATA"}}
        env.update(PYTHONDONTWRITEBYTECODE="1", PYTHONUTF8="1")
        # Fixed trusted paths, no shell. Worker never receives the internal key.
        result = subprocess.run([str(python), "-B", str(script)], input=raw, capture_output=True,
                                cwd=root, env=env, timeout=4)
        if result.returncode or len(result.stdout) > 65_536:
            raise ValueError("Interpretation failed")
        answer = json.loads(result.stdout)
        if not isinstance(answer, dict):
            raise ValueError("Invalid interpretation")
        return answer
    except subprocess.TimeoutExpired:
        raise HTTPException(status_code=504, detail="INTERPRETATION_TIMEOUT") from None
    except Exception:
        raise HTTPException(status_code=503, detail="INTERPRETATION_UNAVAILABLE") from None
