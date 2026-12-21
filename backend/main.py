from typing import List, Optional

from fastapi import Depends, FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

from config import settings
from services.gemini_service import analyze_page

app = FastAPI(title="UNCAP Backend", version=settings.APP_VERSION)

_usage = {"total_requests": 0, "total_tokens": 0}


def verify_token(x_api_token: Optional[str] = Header(default="")) -> None:
    if settings.BACKEND_AUTH_TOKEN and x_api_token != settings.BACKEND_AUTH_TOKEN:
        raise HTTPException(status_code=401, detail="Invalid backend auth token")


class AnalyzePayload(BaseModel):
    url: str = Field(..., max_length=500)
    title: str = Field(default="", max_length=200)
    visible_text: str = Field(default="", max_length=2000)
    button_labels: List[str] = Field(default_factory=list, max_length=20)
    enabled_buttons: List[str] = Field(default_factory=list, max_length=20)
    timer_text: str = Field(default="", max_length=120)
    destination_hint: str = Field(default="", max_length=200)
    model: str = Field(default=settings.DEFAULT_MODEL, max_length=60)


@app.get("/health")
def health():
    return {
        "status": "ok",
        "gemini_configured": bool(settings.GEMINI_API_KEY),
        "mode": "gemini-live" if settings.GEMINI_API_KEY else "local-fixture",
        "version": settings.APP_VERSION,
    }


@app.post("/api/ai/test", dependencies=[Depends(verify_token)])
def ai_test():
    return health()


@app.post("/api/ai/analyze", dependencies=[Depends(verify_token)])
def ai_analyze(payload: AnalyzePayload):
    if _usage["total_requests"] >= settings.DAILY_REQUEST_LIMIT:
        raise HTTPException(status_code=429, detail="Daily API request limit reached")
    res, _ = analyze_page(
        url=payload.url,
        title=payload.title,
        visible_text=payload.visible_text,
        button_labels=payload.button_labels,
        enabled_buttons=payload.enabled_buttons,
        timer_text=payload.timer_text,
        destination_hint=payload.destination_hint,
        model=payload.model,
    )
    _usage["total_requests"] += 1
    _usage["total_tokens"] += int(res.get("tokensUsed", 0))
    return res


@app.get("/api/ai/models")
def ai_models():
    return {"models": settings.SUPPORTED_MODELS}


@app.get("/api/usage")
def usage():
    return {
        "total_requests": _usage["total_requests"],
        "total_tokens": _usage["total_tokens"],
        "daily_limit": settings.DAILY_REQUEST_LIMIT,
    }


@app.get("/api/version")
def version():
    return {"app": "UNCAP", "version": settings.APP_VERSION}
