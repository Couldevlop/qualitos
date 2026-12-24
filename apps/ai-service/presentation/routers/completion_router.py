"""POST /v1/ai/complete."""
from __future__ import annotations

from fastapi import APIRouter, Depends, HTTPException

from application.usecase.complete_text import CompleteTextRequest
from domain.model.errors import (
    ImageNotSupportedError,
    PiiViolationError,
    PromptInjectionError,
    ProviderUnavailableError,
)
from domain.model.provider_credentials import ProviderCredentials
from domain.model.tenant import UserContext
from presentation.container import Container
from presentation.schemas.completion import (
    CitationSchema,
    CompletionRequestSchema,
    CompletionResponseSchema,
    ProvidersResponseSchema,
    ProviderStatusSchema,
)
from presentation.provider_defaults import DEFAULT_PROVIDER
from presentation.security import current_user, provider_credentials

router = APIRouter(prefix="/v1/ai", tags=["ai"])
_container = Container.build_default()


@router.post(
    "/complete",
    response_model=CompletionResponseSchema,
    summary="Generate a guarded completion via the AIProvider port",
)
def complete(
    payload: CompletionRequestSchema,
    user: UserContext = Depends(current_user),
    credentials: ProviderCredentials = Depends(provider_credentials),
) -> CompletionResponseSchema:
    try:
        result = _container.complete_text(credentials).execute(
            user,
            CompleteTextRequest(
                system_prompt=payload.system_prompt,
                user_prompt=payload.user_prompt,
                provider=payload.provider,
                max_tokens=payload.max_tokens,
                temperature=payload.temperature,
                reject_on_pii=payload.reject_on_pii,
                response_format=payload.response_format,
                image_base64=payload.image_base64,
            ),
        )
    except PromptInjectionError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc
    except PiiViolationError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc
    except ImageNotSupportedError as exc:
        # 415 et non 422 : le moteur distingue un modèle sans vision d'une requête refusée.
        raise HTTPException(status_code=415, detail=str(exc)) from exc
    except ProviderUnavailableError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc

    resp = result.response
    return CompletionResponseSchema(
        text=resp.text,
        provider=resp.provider.value,
        confidence=resp.confidence.value,
        confidence_method=resp.confidence.method,
        citations=[
            CitationSchema(document_id=c.document_id, score=c.score, excerpt=c.excerpt)
            for c in resp.citations
        ],
        pii_findings=list(result.pii_findings),
        injection_score=result.injection_score,
        tokens_used=resp.tokens_used,
        latency_ms=resp.latency_ms,
    )


@router.get(
    "/providers",
    response_model=ProvidersResponseSchema,
    summary="List the LLM providers and whether each one is configured",
)
async def providers(
    user: UserContext = Depends(current_user),
) -> ProvidersResponseSchema:
    """Lets the engine refuse to pin a tenant on a provider that cannot answer.

    Only the provider names and a yes/no are returned, never a key, a URL or a model.
    """
    del user  # authentication is the point; the answer does not depend on the tenant
    return ProvidersResponseSchema(
        default_provider=DEFAULT_PROVIDER.value,
        providers=[
            ProviderStatusSchema(name=name.value, configured=provider.is_configured())
            for name, provider in sorted(_container.providers.items(), key=lambda kv: kv[0].value)
        ],
    )
