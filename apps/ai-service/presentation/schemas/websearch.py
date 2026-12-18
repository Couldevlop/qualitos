"""Schémas de la recherche web d'appui aux procédures (ADR 0167)."""
from __future__ import annotations

from pydantic import BaseModel, ConfigDict, Field


class ProcedureWebSearchRequestSchema(BaseModel):
    # Champs inconnus refusés : rien d'autre que des codes ne doit pouvoir entrer.
    model_config = ConfigDict(extra="forbid")

    referentiels: list[str] = Field(default_factory=list, max_length=10)
    categorie: str = Field(..., max_length=8)
    sous_categorie: str = Field(..., max_length=16)
    secteur: str = Field(..., max_length=32)
    type: str = Field(..., max_length=16)
    max_results: int = Field(default=5, ge=1, le=8)


class WebResultSchema(BaseModel):
    title: str
    url: str
    snippet: str


class ProcedureWebSearchResponseSchema(BaseModel):
    query: str
    results: list[WebResultSchema]
