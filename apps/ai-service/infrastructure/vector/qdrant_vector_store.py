"""Qdrant adapter â€” collection-per-tenant.

Lazy import of qdrant-client; falls back to an in-memory adapter when the
package is missing (dev/test).
"""
from __future__ import annotations

import os
from datetime import datetime, timezone
from uuid import NAMESPACE_URL, UUID, uuid5

from domain.model.rag import RagDocument
from domain.model.errors import VectorStoreUnavailableError
from domain.port.vector_store import CollectionErasure, FragmentScope, VectorStore
from .in_memory_vector_store import InMemoryVectorStore


#: Fixed namespace of the point ids. Changing it would orphan every stored point:
#: a re-indexed fragment would no longer overwrite its previous copy.
POINT_NAMESPACE = uuid5(NAMESPACE_URL, "https://qualitos.io/rag/point")

#: Payload key holding the logical fragment key (`<source_id>#<n>`), which
#: Qdrant cannot take as a point id.
DOCUMENT_KEY = "document_id"


def _collection_name(tenant_id: UUID) -> str:
    return f"qos_tenant_{str(tenant_id).replace('-', '')}"


def point_id(document_id: str) -> str:
    """The Qdrant point id of a fragment.

    Qdrant accepts only an unsigned integer or a UUID as point id; the logical
    key `ged-<uuid>#3` is neither and is refused. A uuid5 of that key is stable:
    re-indexing the same fragment overwrites its point instead of duplicating it.
    """
    return str(uuid5(POINT_NAMESPACE, document_id))


class QdrantVectorStore(VectorStore):
    """Per-tenant collections â€” hard isolation."""

    def __init__(
        self,
        url: str | None = None,
        api_key: str | None = None,
        dimension: int = 1024,
        client: object | None = None,
    ) -> None:
        self._url = url or os.environ.get("QDRANT_URL", "http://qdrant:6333")
        self._api_key = api_key or os.environ.get("QDRANT_API_KEY")
        self._dim = dimension
        self._client = client
        self._fallback = InMemoryVectorStore()
        if self._client is None:
            try:  # pragma: no cover
                from qdrant_client import QdrantClient

                self._client = QdrantClient(url=self._url, api_key=self._api_key)
            except Exception:
                self._client = None

    def upsert(
        self,
        tenant_id: UUID,
        documents: list[RagDocument],
        embeddings: list[list[float]],
    ) -> int:
        if len(documents) != len(embeddings):
            raise ValueError("documents/embeddings length mismatch")
        if self._client is None:
            return self._fallback.upsert(tenant_id, documents, embeddings)
        from qdrant_client.http.models import (  # type: ignore[import-not-found]
            Distance,
            PointStruct,
            VectorParams,
        )

        coll = _collection_name(tenant_id)
        if not self._client.collection_exists(coll):  # type: ignore[union-attr]
            self._client.create_collection(  # type: ignore[union-attr]
                collection_name=coll,
                vectors_config=VectorParams(size=self._dim, distance=Distance.COSINE),
            )
        points = [
            PointStruct(
                id=point_id(d.document_id),
                vector=[float(x) for x in vector],
                payload={
                    "content": d.content,
                    "tenant_id": str(d.tenant_id),
                    "indexed_at": d.indexed_at.isoformat(),
                    **d.metadata,
                    # After the metadata: a metadata entry cannot overwrite the key.
                    DOCUMENT_KEY: d.document_id,
                },
            )
            for d, vector in zip(documents, embeddings)
        ]
        self._client.upsert(collection_name=coll, points=points)  # type: ignore[union-attr]
        return len(points)

    def search(
        self,
        tenant_id: UUID,
        query_embedding: list[float],
        top_k: int,
        min_score: float,
    ) -> list[tuple[RagDocument, float]]:
        if self._client is None:
            return self._fallback.search(tenant_id, query_embedding, top_k, min_score)
        coll = _collection_name(tenant_id)
        if not self._client.collection_exists(coll):  # type: ignore[union-attr]
            return []
        hits = self._client.search(  # type: ignore[union-attr]
            collection_name=coll,
            query_vector=query_embedding,
            limit=top_k,
            score_threshold=min_score,
        )
        out: list[tuple[RagDocument, float]] = []
        for h in hits:
            payload = h.payload or {}
            doc = RagDocument(
                # The logical key, not the uuid5: callers map it back to its source.
                document_id=str(payload.get(DOCUMENT_KEY) or h.id),
                tenant_id=tenant_id,
                content=payload.get("content", ""),
                metadata={
                    k: str(v)
                    for k, v in payload.items()
                    if k not in {"content", "tenant_id", "indexed_at", DOCUMENT_KEY}
                },
                indexed_at=datetime.fromisoformat(
                    payload.get("indexed_at", datetime.now(timezone.utc).isoformat())
                ),
            )
            out.append((doc, float(h.score)))
        return out

    def delete_fragments(self, tenant_id: UUID, scope: FragmentScope) -> None:
        if self._client is None:
            self._fallback.delete_fragments(tenant_id, scope)
            return
        from qdrant_client.http.models import (  # type: ignore[import-not-found]
            FieldCondition,
            Filter,
            FilterSelector,
            MatchValue,
        )

        if scope.source_id:
            selected = Filter(
                must=[FieldCondition(key="source_id", match=MatchValue(value=scope.source_id))]
            )
        else:
            selected = Filter(
                must=[FieldCondition(key="document", match=MatchValue(value=scope.document))],
                must_not=(
                    [FieldCondition(key="source_id", match=MatchValue(value=scope.keep_source_id))]
                    if scope.keep_source_id
                    else None
                ),
            )
        # The collection is the tenant's own: the filter never reaches another one.
        coll = _collection_name(tenant_id)
        try:
            if not self._client.collection_exists(coll):  # type: ignore[union-attr]
                return
            self._client.delete(  # type: ignore[union-attr]
                collection_name=coll,
                points_selector=FilterSelector(filter=selected),
                wait=True,
            )
        except Exception as exc:
            raise VectorStoreUnavailableError(
                f"Qdrant refused or failed to purge fragments of {coll}: {type(exc).__name__}"
            ) from exc

    def delete_collection(self, tenant_id: UUID) -> CollectionErasure:
        # Without a reachable Qdrant client, nothing can be said about the
        # collection held by the server: answering "deleted" from the in-memory
        # fallback would put an unverified erasure in a certificate.
        if self._client is None:
            raise VectorStoreUnavailableError(
                "Qdrant client unavailable: the tenant collection cannot be erased"
            )
        coll = _collection_name(tenant_id)
        try:
            if self._client.collection_exists(coll):  # type: ignore[union-attr]
                self._client.delete_collection(coll)  # type: ignore[union-attr]
            still_there = bool(self._client.collection_exists(coll))  # type: ignore[union-attr]
        except Exception as exc:
            raise VectorStoreUnavailableError(
                f"Qdrant refused or failed to erase collection {coll}: {type(exc).__name__}"
            ) from exc
        if still_there:
            raise VectorStoreUnavailableError(
                f"Qdrant collection {coll} still exists after deletion"
            )
        return CollectionErasure(collection=coll)
