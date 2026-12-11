import os
import secrets
import asyncio
from contextlib import asynccontextmanager
from typing import Annotated
from uuid import UUID

from fastapi import FastAPI, Header, Depends, HTTPException
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel, ConfigDict, Field

LIMIT = 1_048_576
MAX_POINT = 1_000_000_000


class DistributionRequest(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)
    requestId: str = Field(pattern=r"^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
    points: list[Annotated[int, Field(strict=True, ge=0, le=MAX_POINT)]] = Field(max_length=10_000)
    bucketWidth: int = Field(strict=True, ge=1, le=MAX_POINT)


def distribute(value: DistributionRequest):
    UUID(value.requestId)
    size = (MAX_POINT + value.bucketWidth - 1) // value.bucketWidth
    if size > 100:
        raise HTTPException(status_code=422, detail="INVALID_BUCKET_WIDTH")
    buckets = [{"lower": i * value.bucketWidth, "upper": min((i + 1) * value.bucketWidth, MAX_POINT),
                "upperInclusive": i == size - 1, "count": 0} for i in range(size)]
    for point in value.points:
        buckets[min(point // value.bucketWidth, size - 1)]["count"] += 1
    return {"apiVersion": 1, "requestId": value.requestId, "validCount": len(value.points), "buckets": buckets}


async def authorize(x_internal_key: Annotated[str | None, Header()] = None):
    expected = os.environ.get("INTERNAL_API_KEY", "")
    if len(expected) < 32 or x_internal_key is None or not secrets.compare_digest(x_internal_key.encode(), expected.encode()):
        raise HTTPException(status_code=401, detail="UNAUTHORIZED")


from app.research_worker import ResearchWorker, interpret_reusable


@asynccontextmanager
async def lifespan(app):
    root, python = os.environ.get("ERP_CHATBOT_RESEARCH_ROOT"), os.environ.get("ERP_CHATBOT_PYTHON")
    app.state.research_worker = None
    worker = ResearchWorker(python, root) if root and python else None
    try:
        if worker:
            await asyncio.to_thread(worker.start)
            app.state.research_worker = worker
        yield
    finally:
        if worker:
            await asyncio.to_thread(worker.close)
        app.state.research_worker = None


api = FastAPI(docs_url=None, redoc_url=None, openapi_url=None, lifespan=lifespan)


@api.exception_handler(RequestValidationError)
async def validation_error(request, error):
    # Pydantic's default detail includes rejected input; deliberately do not return it.
    return JSONResponse({"code": "INVALID_REQUEST"}, status_code=422)


@api.get("/internal/health", dependencies=[Depends(authorize)])
async def health():
    worker = getattr(api.state, "research_worker", None)
    if worker is not None and not worker.ready:
        raise HTTPException(status_code=503, detail="INTERPRETATION_UNAVAILABLE")
    return {"status": "ready", "apiVersion": 1}


@api.post("/internal/v1/emp2/distribution", dependencies=[Depends(authorize)])
async def distribution(value: DistributionRequest):
    return distribute(value)


from app.chatbot import InterpretRequest


@api.post("/internal/v1/chatbot/interpret", dependencies=[Depends(authorize)])
def chatbot_interpret(value: InterpretRequest):
    return interpret_reusable(value, getattr(api.state, "research_worker", None))


class LimitedBody:
    """Read at most LIMIT bytes before invoking FastAPI, including chunked input."""
    def __init__(self, inner):
        self.inner = inner

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http":
            return await self.inner(scope, receive, send)
        chunks, length = [], 0
        while True:
            message = await receive()
            if message["type"] == "http.disconnect":
                return
            chunk = message.get("body", b"")
            length += len(chunk)
            if length > LIMIT:
                return await JSONResponse({"code": "TOO_LARGE"}, status_code=422)(scope, receive, send)
            chunks.append(chunk)
            if not message.get("more_body", False):
                break
        consumed = False

        async def replay():
            nonlocal consumed
            if not consumed:
                consumed = True
                return {"type": "http.request", "body": b"".join(chunks), "more_body": False}
            return await receive()

        await self.inner(scope, replay, send)


app = LimitedBody(api)
