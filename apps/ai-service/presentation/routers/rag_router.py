"""POST /v1/ai/rag/query."""
from __future__ import annotations

from fastapi import APIRouter, Depends, HTTPException

from application.usecase.rag_ingest import SourceDocument, UnlicensedSourceError
from application.usecase.rag_query import RagQueryRequest, RagRetrieveRequest
from domain.model.errors import (
    PromptInjectionError,
    ProviderUnavailableError,
    VectorStoreUnavailableError,
)
from domain.model.provider_credentials import ProviderCredentials
from domain.model.tenant import UserContext
from domain.port.vector_store import FragmentScope
from presentation.container import Container
from presentation.schemas.rag import (
    RagCollectionErasureSchema,
    RagDocumentSchema,
    RagIngestRequestSchema,
    RagIngestResponseSchema,
    RagPurgeRequestSchema,
    RagPurgeResponseSchema,
    RagQueryRequestSchema,
    RagQueryResponseSchema,
    RagRetrieveRequestSchema,
    RagRetrieveResponseSchema,
)
from presentation.security import current_user, provider_credentials

router = APIRouter(prefix="/v1/ai/rag", tags=["rag"])
_container = Container.build_default()


@router.post(
    "/query",
    response_model=RagQueryResponseSchema,
    summary="RAG over the tenant's quality corpus",
)
def query(
    payload: RagQueryRequestSchema,
    user: UserContext = Depends(current_user),
    credentials: ProviderCredentials = Depends(provider_credentials),
) -> RagQueryResponseSchema:
    try:
        result = _container.rag_query(credentials).execute(
            user,
            RagQueryRequest(
                question=payload.question,
                top_k=payload.top_k,
                min_score=payload.min_score,
                provider=payload.provider,
            ),
        )
    except PromptInjectionError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc
    except ProviderUnavailableError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
    docs = [
        RagDocumentSchema(document_id=d.document_id, score=s, excerpt=d.content[:200])
        for d, s in zip(result.rag.documents, result.rag.scores)
    ]
    return RagQueryResponseSchema(
        answer=result.rag.answer,
        documents=docs,
        confidence=result.confidence.value,
        confidence_method=result.confidence.method,
        explanation=result.rag.explanation,
    )


@router.post(
    "/retrieve",
    response_model=RagRetrieveResponseSchema,
    summary="Passages of the tenant's corpus, without any model call",
)
def retrieve(
    payload: RagRetrieveRequestSchema,
    user: UserContext = Depends(current_user),
) -> RagRetrieveResponseSchema:
    """Retrieval only (ADR 0046): the caller grounds its own prompt with the
    passages, which then cross the gateway once, through its own guards. No
    answer is drafted, so no context is sent to any provider here (§18.2 #4).
    The collection is the token tenant's, never the payload's (§18.2 #2).
    """
    try:
        passages = _container.rag_query().retrieve(
            user,
            RagRetrieveRequest(
                question=payload.question,
                top_k=payload.top_k,
                min_score=payload.min_score,
            ),
        )
    except PromptInjectionError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc
    return RagRetrieveResponseSchema(
        documents=[
            RagDocumentSchema(document_id=p.document_id, score=p.score, excerpt=p.excerpt)
            for p in passages
        ]
    )


@router.post(
    "/ingest",
    response_model=RagIngestResponseSchema,
    summary="Index real tenant documents into the tenant's corpus",
)
def ingest(
    payload: RagIngestRequestSchema,
    user: UserContext = Depends(current_user),
) -> RagIngestResponseSchema:
    """Index documents the tenant already owns.

    The collection is derived from the JWT tenant, never from the payload
    (§18.2 #2) — a caller cannot write into another tenant's corpus.

    Only the trusted service client of the quality engine may call it (its
    `client_credentials` token, tenant from X-Tenant-Id, ADR 0048), as for
    `/purge` and `/collection`: the engine feeds the corpus from the published
    GED versions. A tenant user's token, admin roles included, is refused with
    403 before anything is read — otherwise any member could plant text in the
    corpus the whole organisation's drafting relies on.
    """
    if not user.service_client:
        raise HTTPException(
            status_code=403,
            detail="reserved to the trusted service client (corpus feeding)",
        )
    try:
        sources = [
            SourceDocument(
                source_id=s.source_id,
                title=s.title,
                content=s.content,
                origin=s.origin,
                licence=s.licence,
                version=s.version,
                url=s.url,
                document=s.document,
            )
            for s in payload.sources
        ]
    except UnlicensedSourceError as exc:
        raise HTTPException(status_code=422, detail=str(exc)) from exc
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc

    result = _container.rag_ingest().execute(user, sources)
    return RagIngestResponseSchema(
        documents_read=result.documents_read,
        fragments_indexed=result.fragments_indexed,
        skipped_empty=result.skipped_empty,
    )


@router.post(
    "/purge",
    response_model=RagPurgeResponseSchema,
    summary="Remove fragments of a document or a version from the caller's corpus",
)
def purge(
    payload: RagPurgeRequestSchema,
    user: UserContext = Depends(current_user),
) -> RagPurgeResponseSchema:
    """Purge the fragments of the versions a new version replaces.

    Only the trusted service client of the quality engine may call it (its
    `client_credentials` token, tenant from X-Tenant-Id, ADR 0048), as for
    `/collection`: a tenant user's token, admin roles included, is refused with
    403 before anything is purged. The collection is the token tenant's, never
    the payload's (§18.2 #2). A scope naming neither a document nor a version
    is refused with 400 — an empty filter would erase the whole collection.
    503 when the store cannot carry the deletion out.
    """
    if not user.service_client:
        raise HTTPException(
            status_code=403,
            detail="reserved to the trusted service client (purge of replaced versions)",
        )
    try:
        scope = FragmentScope(
            document=payload.document,
            source_id=payload.source_id,
            keep_source_id=payload.keep_source_id,
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    try:
        _container.rag_ingest().purge(user, scope)
    except VectorStoreUnavailableError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
    return RagPurgeResponseSchema(purged=True)


@router.delete(
    "/collection",
    response_model=RagCollectionErasureSchema,
    summary="Erase the caller's tenant corpus (end of contract, GDPR art. 17)",
)
def forget(user: UserContext = Depends(current_user)) -> RagCollectionErasureSchema:
    """Drop the whole collection of the tenant named by the validated token.

    The tenant is never read from a path or a body (§18.2 #2): a caller can only
    erase the corpus it is authenticated for. The answer is 200 only once the
    store has confirmed the collection is gone, because the end-of-contract
    certificate quotes it; otherwise 503.

    Only the trusted service client of the quality engine may call it (its
    `client_credentials` token, tenant from X-Tenant-Id, ADR 0048): the engine
    calls it once, at the certified end-of-contract purge. A tenant user's
    token, admin roles included, is refused with 403 before anything is erased
    — otherwise any member could wipe the corpus of the whole organisation.
    """
    if not user.service_client:
        raise HTTPException(
            status_code=403,
            detail="reserved to the trusted service client (end-of-contract purge)",
        )
    try:
        erasure = _container.rag_ingest().forget_tenant(user)
    except VectorStoreUnavailableError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc
    return RagCollectionErasureSchema(collection=erasure.collection, deleted=True)
