"""Completion API schemas."""
from __future__ import annotations

import base64
import binascii
import json
from typing import Any, Literal

from pydantic import BaseModel, Field, field_validator

from domain.model.completion import ProviderName
from presentation.provider_defaults import DEFAULT_PROVIDER

_SCHEMA_MAX_CHARS = 4000
# 10 Mio d'image, la limite des pièces d'une NC côté moteur, une fois en base64.
_IMAGE_MAX_CHARS = 4 * ((10 * 1024 * 1024 + 2) // 3)
_IMAGE_SIGNATURES = (b"\xff\xd8\xff", b"\x89PNG\r\n\x1a\n")


class CompletionRequestSchema(BaseModel):
    system_prompt: str = Field(
        default="You are a QualitOS quality assistant.", max_length=4000
    )
    # Plafond aligné sur qualitos.ai.guard.max-prompt-chars côté moteur
    # (20 000, ADR 0017). Deux bornes différentes sur le même flux donnaient un
    # refus 422 systématique dès 8 000 caractères, soit tout contrat réel.
    user_prompt: str = Field(..., min_length=1, max_length=20000)
    provider: ProviderName = DEFAULT_PROVIDER
    max_tokens: int = Field(default=512, ge=1, le=8192)
    temperature: float = Field(default=0.2, ge=0.0, le=2.0)
    reject_on_pii: bool = False
    # Sortie structurée : "json", ou un schéma JSON (objet). Ollama la contraint
    # (`format`), les autres fournisseurs l'ignorent ; l'appelant valide la réponse.
    response_format: Literal["json"] | dict[str, Any] | None = None

    # Une image jointe (JPEG ou PNG, base64), pour un fournisseur qui en lit une ; les
    # autres la refusent (415). Le filtre de données personnelles ne lit que du texte :
    # le moteur n'en envoie qu'au modèle local.
    image_base64: str | None = Field(default=None, max_length=_IMAGE_MAX_CHARS, repr=False)

    @field_validator("image_base64")
    @classmethod
    def _jpeg_or_png(cls, v: str | None) -> str | None:
        if v is None:
            return v
        try:
            raw = base64.b64decode(v, validate=True)
        except (binascii.Error, ValueError) as exc:
            raise ValueError("image_base64 is not valid base64") from exc
        if not raw.startswith(_IMAGE_SIGNATURES):
            raise ValueError("image_base64 must be a JPEG or a PNG")
        return v

    @field_validator("response_format")
    @classmethod
    def _bounded_schema(cls, v: object) -> object:
        # Borne alignée sur system_prompt (4 000) : le schéma est une consigne de
        # forme, pas un document ; il ne doit pas servir à faire grossir la requête.
        if isinstance(v, dict) and len(json.dumps(v, ensure_ascii=False, separators=(",", ":"))) > _SCHEMA_MAX_CHARS:
            raise ValueError(f"response_format schema exceeds {_SCHEMA_MAX_CHARS} characters")
        return v


class CitationSchema(BaseModel):
    document_id: str
    score: float
    excerpt: str


class ProviderStatusSchema(BaseModel):
    name: str
    configured: bool


class ProvidersResponseSchema(BaseModel):
    """Which providers can answer here, and which one a request without ``provider`` gets."""

    default_provider: str
    providers: list[ProviderStatusSchema]


class CompletionResponseSchema(BaseModel):
    text: str
    provider: str
    confidence: float
    confidence_method: str
    citations: list[CitationSchema]
    pii_findings: list[str]
    injection_score: float
    tokens_used: int
    latency_ms: int
