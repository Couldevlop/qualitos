"""Requirement ranking — API schemas (ADR 0181)."""
from __future__ import annotations

from pydantic import BaseModel, Field


class RequirementTextSchema(BaseModel):
    key: str = Field(..., min_length=1, max_length=100)
    text: str = Field(..., min_length=1, max_length=4000)


class RankRequirementsRequestSchema(BaseModel):
    document: str = Field(
        ..., min_length=1, max_length=2000, description="Title and opening of the document"
    )
    requirements: list[RequirementTextSchema] = Field(..., min_length=1, max_length=500)
    limit: int = Field(default=3, ge=1, le=10)


class RankedRequirementSchema(BaseModel):
    key: str
    score: float = Field(..., description="Cosine proximity; not a confidence")


class RankRequirementsResponseSchema(BaseModel):
    ranked: list[RankedRequirementSchema]
