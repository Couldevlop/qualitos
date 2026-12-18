"""Vector store port — Qdrant adapter lives in infrastructure/vector/."""
from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass
from uuid import UUID

from domain.model.rag import RagDocument


@dataclass(frozen=True)
class CollectionErasure:
    """What the store observed when erasing a tenant's collection.

    The absence of the collection AFTERWARDS is what the adapter guarantees
    by returning at all.
    An adapter that cannot establish it raises `VectorStoreUnavailableError`
    instead of returning: an erasure certificate must not assert a deletion
    nobody checked.
    """

    collection: str


@dataclass(frozen=True)
class FragmentScope:
    """Which fragments of ONE tenant collection a purge removes.

    Exactly one of `document` (every version of a document) or `source_id`
    (one version) is set. `keep_source_id` narrows a document scope: the
    version just indexed stays, the earlier ones go.
    A blank scope is refused here, not only at the edge: an empty payload
    filter would select — and erase — the whole collection.
    """

    document: str = ""
    source_id: str = ""
    keep_source_id: str = ""

    def __post_init__(self) -> None:
        document = self.document.strip()
        source_id = self.source_id.strip()
        if bool(document) == bool(source_id):
            raise ValueError("exactly one of document or source_id is required")
        if self.keep_source_id.strip() and not document:
            raise ValueError("keep_source_id only narrows a document scope")
        object.__setattr__(self, "document", document)
        object.__setattr__(self, "source_id", source_id)
        object.__setattr__(self, "keep_source_id", self.keep_source_id.strip())


class VectorStore(ABC):
    """Tenant-scoped vector store.

    Adapters MUST use one collection per tenant (or apply a hard tenant filter
    on every search) — cross-tenant leaks are unacceptable.
    """

    @abstractmethod
    def upsert(
        self,
        tenant_id: UUID,
        documents: list[RagDocument],
        embeddings: list[list[float]],
    ) -> int:
        """Insert/update documents in the tenant's collection. Returns count.

        The vector is passed EXPLICITLY, one per document and in the same order.
        Computing it belongs to the application layer, which owns the embedder;
        an adapter that had to derive it would either duplicate that dependency
        or — as the previous contract did — smuggle the vector through a
        `metadata['embedding']` CSV string that nothing ever produced, leaving
        every stored document unreachable.
        """

    @abstractmethod
    def search(
        self,
        tenant_id: UUID,
        query_embedding: list[float],
        top_k: int,
        min_score: float,
    ) -> list[tuple[RagDocument, float]]:
        """Search the tenant's collection. Returns (doc, score) pairs."""

    @abstractmethod
    def delete_fragments(self, tenant_id: UUID, scope: FragmentScope) -> None:
        """Remove the fragments of the tenant's collection matching `scope`.

        Matches on the fragment payload (`document`, `source_id`), never
        outside the tenant's own collection. A missing collection is a no-op.
        Raises `VectorStoreUnavailableError` when the store refuses or fails.
        """

    @abstractmethod
    def delete_collection(self, tenant_id: UUID) -> CollectionErasure:
        """Tenant offboarding (GDPR right-to-erasure).

        Returns only once the collection is verifiably gone; raises
        `VectorStoreUnavailableError` when that cannot be established.
        """
