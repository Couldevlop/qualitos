"""POST /v1/ai/guard/screen: per-fragment prompt-injection screening (LLM01)."""
from __future__ import annotations

from typing import Annotated

from fastapi import APIRouter, Depends
from pydantic import BaseModel, Field

from domain.model.tenant import UserContext
from presentation.container import Container
from presentation.security import current_user

router = APIRouter(prefix="/v1/ai/guard", tags=["guard"])
_container = Container.build_default()


class ScreenRequestSchema(BaseModel):
    fragments: list[Annotated[str, Field(max_length=20_000)]] = Field(..., min_length=1, max_length=40)


class ScreenedFragmentSchema(BaseModel):
    suspicious: bool
    score: float
    rationale: str


class ScreenResponseSchema(BaseModel):
    results: list[ScreenedFragmentSchema]


@router.post(
    "/screen",
    response_model=ScreenResponseSchema,
    summary="Screens each fragment with the completion's injection filter; no model call",
)
def screen(
    payload: ScreenRequestSchema,
    user: UserContext = Depends(current_user),
) -> ScreenResponseSchema:
    """One verdict per fragment, in order (authenticated callers only)."""
    results = _container.screen_prompts().execute(payload.fragments)
    return ScreenResponseSchema(
        results=[
            ScreenedFragmentSchema(suspicious=r.suspicious, score=r.score, rationale=r.rationale)
            for r in results
        ]
    )
