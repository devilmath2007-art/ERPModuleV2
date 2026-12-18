"""Internal interpretation only; no Oracle, session cookies, staff or counts."""
import json
import logging
import time
from uuid import UUID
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
    defaultAsOf: str | None = Field(default=None, pattern=r"^\d{4}-\d{2}-\d{2}$")
    candidateVersion: str = Field(pattern=r"^[0-9a-f-]{36}$")
    organizations: list[Organization] = Field(min_length=1, max_length=500)
    messages: list[Annotated[str, Field(min_length=1, max_length=1000)]] = Field(min_length=1, max_length=16)


LOGGER = logging.getLogger("uvicorn.error")


def _diagnostic(request_id, started, error_type, status, returncode):
    try:
        request_id = str(UUID(request_id))
    except (ValueError, TypeError, AttributeError):
        request_id = "none"
    LOGGER.log(logging.INFO if error_type == "NONE" else logging.WARNING,
               "i01_worker request_id=%s internal_status=%d elapsed_ms=%d error_type=%s returncode=%s",
               request_id, status, int((time.monotonic() - started) * 1000), error_type,
               returncode if type(returncode) is int else "none")


def interpret(value: InterpretRequest):
    started = time.monotonic()
    error_type, returncode = "CONFIG_ERROR", None
    try:
        root = Path(os.environ["ERP_CHATBOT_RESEARCH_ROOT"]).resolve(strict=True)
        python = Path(os.environ["ERP_CHATBOT_PYTHON"]).resolve(strict=True)
        script = root / "erp_interpret.py"
        if not script.is_file() or script.resolve().parent != root or not python.is_file():
            raise ValueError("Trusted local worker unavailable")
        error_type = "REQUEST_ERROR"
        raw = value.model_dump_json().encode("utf-8")
        if len(raw) > 65_536:
            raise ValueError("Input limit")
        env = {key: val for key, val in os.environ.items() if key.upper() in
               {"SYSTEMROOT", "WINDIR", "PATH", "TEMP", "TMP", "USERPROFILE", "APPDATA", "LOCALAPPDATA"}}
        env.update(PYTHONDONTWRITEBYTECODE="1", PYTHONUTF8="1")
        # Fixed trusted paths, no shell. Worker never receives the internal key.
        error_type = "PROCESS_ERROR"
        result = subprocess.run([str(python), "-B", str(script)], input=raw, capture_output=True,
                                cwd=root, env=env, timeout=4)
        returncode = result.returncode
        if result.returncode:
            raise ValueError("Interpretation failed")
        error_type = "RESPONSE_TOO_LARGE"
        if len(result.stdout) > 65_536:
            raise ValueError("Interpretation failed")
        error_type = "RESPONSE_ERROR"
        answer = json.loads(result.stdout)
        if not isinstance(answer, dict):
            raise ValueError("Invalid interpretation")
        _diagnostic(value.requestId, started, "NONE", 200, returncode)
        return answer
    except subprocess.TimeoutExpired:
        _diagnostic(value.requestId, started, "TIMEOUT", 504, returncode)
        raise HTTPException(status_code=504, detail="INTERPRETATION_TIMEOUT") from None
    except Exception:
        _diagnostic(value.requestId, started, error_type, 503, returncode)
        raise HTTPException(status_code=503, detail="INTERPRETATION_UNAVAILABLE") from None
