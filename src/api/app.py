from __future__ import annotations

import hmac
import os
from functools import lru_cache
from pathlib import Path
from collections.abc import Callable
from typing import Annotated

from dotenv import load_dotenv
from fastapi import Depends, FastAPI, Header, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

from src.agent.agent import VPNExpertAgent
from src.agent.llm import OpenAICompatibleClient
from src.rag.ingest import load_data
from src.rag.retriever import Retriever

load_dotenv()


class AskRequest(BaseModel):
    question: str = Field(min_length=2, max_length=2000)


class AskResponse(BaseModel):
    answer: str
    sources: list[str]
    review_notes: list[str]


@lru_cache(maxsize=1)
def get_agent() -> VPNExpertAgent:
    root = Path(os.getenv("KNOWLEDGE_DIR", "data"))
    return VPNExpertAgent(OpenAICompatibleClient(), Retriever(load_data(root)))


@lru_cache(maxsize=1)
def get_firebase_app():
    import firebase_admin
    from firebase_admin import credentials

    project_id = os.getenv("FIREBASE_PROJECT_ID", "").strip()
    if not project_id:
        raise RuntimeError("FIREBASE_PROJECT_ID is not configured")
    try:
        return firebase_admin.get_app("matin-vpn-api")
    except ValueError:
        return firebase_admin.initialize_app(
            credentials.ApplicationDefault(),
            {"projectId": project_id},
            name="matin-vpn-api",
        )


def verify_firebase_id_token(id_token: str) -> None:
    from firebase_admin import auth

    claims = auth.verify_id_token(id_token, app=get_firebase_app())
    if not claims.get("uid"):
        raise ValueError("Firebase token has no user ID")


def create_app(
    agent: VPNExpertAgent | None = None,
    api_token: str | None = None,
    firebase_verifier: Callable[[str], None] | None = None,
) -> FastAPI:
    app = FastAPI(
        title="Matin VPN Specialist AI",
        version="0.2.0",
        description="Persian-first, evidence-grounded technical assistant API.",
        docs_url=None,
        redoc_url=None,
    )
    token = api_token if api_token is not None else os.getenv("API_ACCESS_TOKEN", "")
    allowed_origins = [
        origin.strip()
        for origin in os.getenv("API_ALLOWED_ORIGINS", "").split(",")
        if origin.strip()
    ]
    if allowed_origins:
        app.add_middleware(
            CORSMiddleware,
            allow_origins=allowed_origins,
            allow_credentials=False,
            allow_methods=["POST", "GET"],
            allow_headers=["Content-Type", "X-API-Key", "Authorization"],
        )

    def authenticate(
        x_api_key: Annotated[str | None, Header(alias="X-API-Key")] = None,
        authorization: Annotated[str | None, Header()] = None,
    ) -> None:
        firebase_project = os.getenv("FIREBASE_PROJECT_ID", "").strip()
        if firebase_project:
            if not authorization or not authorization.startswith("Bearer "):
                raise HTTPException(status_code=401, detail="A Firebase ID token is required")
            id_token = authorization.removeprefix("Bearer ").strip()
            if not id_token:
                raise HTTPException(status_code=401, detail="Invalid Firebase ID token")
            try:
                (firebase_verifier or verify_firebase_id_token)(id_token)
            except Exception as exc:
                raise HTTPException(status_code=401, detail="Invalid Firebase ID token") from exc
            return

        if not token:
            raise HTTPException(status_code=503, detail="API authentication is not configured")
        if not x_api_key or not hmac.compare_digest(x_api_key, token):
            raise HTTPException(status_code=401, detail="Invalid API key")

    @app.get("/health")
    def health() -> dict[str, str]:
        return {"status": "ok", "service": "matin-vpn-specialist-ai"}

    @app.post("/v1/ask", response_model=AskResponse, dependencies=[Depends(authenticate)])
    def ask(payload: AskRequest) -> AskResponse:
        active_agent = agent or get_agent()
        try:
            result = active_agent.answer(payload.question)
        except Exception as exc:
            # Keep provider URLs, headers, and local paths out of client-visible errors.
            raise HTTPException(status_code=502, detail="The AI provider could not complete the request") from exc
        return AskResponse(
            answer=result.answer,
            sources=result.sources,
            review_notes=result.review_notes,
        )

    return app


app = create_app()
