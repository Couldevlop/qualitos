"""In-memory VectorStore — dev/test fallback and demo mode."""
from __future__ import annotations

import math
from uuid import UUID

from domain.model.rag import RagDocument
from domain.port.vector_store import CollectionErasure, FragmentScope, VectorStore


class InMemoryVectorStore(VectorStore):
    """Per-tenant in-memory store (cosine similarity)."""

    def __init__(self) -> None:
        self._docs: dict[UUID, list[tuple[RagDocument, list[float]]]] = {}

    def seed(self, tenant_id: UUID, doc: RagDocument, embedding: list[float]) -> None:
        self._docs.setdefault(tenant_id, []).append((doc, embedding))

    def upsert(
        self,
        tenant_id: UUID,
        documents: list[RagDocument],
        embeddings: list[list[float]],
    ) -> int:
        if len(documents) != len(embeddings):
            raise ValueError("documents/embeddings length mismatch")
        bucket = self._docs.setdefault(tenant_id, [])
        # Re-indexing a document replaces it rather than adding a duplicate:
        # a published procedure that gets a new version must not stay
        # retrievable under its old wording.
        by_id = {d.document_id: i for i, (d, _) in enumerate(bucket)}
        for doc, vector in zip(documents, embeddings):
            existing = by_id.get(doc.document_id)
            if existing is None:
                bucket.append((doc, vector))
            else:
                bucket[existing] = (doc, vector)
        return len(documents)

    def search(
        self,
        tenant_id: UUID,
        query_embedding: list[float],
        top_k: int,
        min_score: float,
    ) -> list[tuple[RagDocument, float]]:
        bucket = self._docs.get(tenant_id, [])
        scored = []
        for doc, emb in bucket:
            score = _cosine(query_embedding, emb)
            if score >= min_score:
                scored.append((doc, score))
        scored.sort(key=lambda x: x[1], reverse=True)
        return scored[:top_k]

    def delete_fragments(self, tenant_id: UUID, scope: FragmentScope) -> None:
        bucket = self._docs.get(tenant_id)
        if bucket is not None:
            bucket[:] = [(d, v) for d, v in bucket if not _in_scope(d, scope)]

    def delete_collection(self, tenant_id: UUID) -> CollectionErasure:
        self._docs.pop(tenant_id, None)
        return CollectionErasure(collection=f"memory:{tenant_id}")


def _in_scope(doc: RagDocument, scope: FragmentScope) -> bool:
    source_id = doc.metadata.get("source_id", "")
    if scope.source_id:
        return source_id == scope.source_id
    return doc.metadata.get("document", "") == scope.document and (
        not scope.keep_source_id or source_id != scope.keep_source_id
    )


def _cosine(a: list[float], b: list[float]) -> float:
    n = min(len(a), len(b))
    if n == 0:
        return 0.0
    dot = sum(a[i] * b[i] for i in range(n))
    na = math.sqrt(sum(x * x for x in a[:n])) or 1.0
    nb = math.sqrt(sum(x * x for x in b[:n])) or 1.0
    return dot / (na * nb)
