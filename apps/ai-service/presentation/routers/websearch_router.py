"""POST /v1/ai/websearch/procedure — recherche web à sens unique (ADR 0167)."""
from __future__ import annotations

from fastapi import APIRouter, Depends, HTTPException

from domain.model.tenant import UserContext
from domain.model.websearch import InvalidSearchCriteriaError, ProcedureSearchCriteria
from presentation.container import Container
from presentation.schemas.websearch import (
    ProcedureWebSearchRequestSchema,
    ProcedureWebSearchResponseSchema,
    WebResultSchema,
)
from presentation.security import current_user

router = APIRouter(prefix="/v1/ai/websearch", tags=["websearch"])
_container = Container.build_default()


@router.post(
    "/procedure",
    response_model=ProcedureWebSearchResponseSchema,
    summary="Web search built only from the closed lists of a new procedure",
)
def search_procedure(
    payload: ProcedureWebSearchRequestSchema,
    user: UserContext = Depends(current_user),
) -> ProcedureWebSearchResponseSchema:
    try:
        criteria = ProcedureSearchCriteria(
            categorie=payload.categorie,
            sous_categorie=payload.sous_categorie,
            secteur=payload.secteur,
            type=payload.type,
            referentiels=tuple(payload.referentiels),
        )
    except InvalidSearchCriteriaError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc
    # WebSearchUnavailableError (DomainError) est rendue en 503 par le gestionnaire commun.
    result = _container.procedure_web_search().execute(user, criteria, payload.max_results)
    return ProcedureWebSearchResponseSchema(
        query=result.query,
        results=[
            WebResultSchema(title=r.title, url=r.url, snippet=r.snippet)
            for r in result.results
        ],
    )
