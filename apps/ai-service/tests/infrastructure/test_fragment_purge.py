"""Purge des fragments d'un document ou d'une version, dans la seule collection du client."""
from __future__ import annotations

from datetime import datetime, timezone
from uuid import UUID

import pytest

from domain.model.errors import VectorStoreUnavailableError
from domain.model.rag import RagDocument
from domain.port.vector_store import FragmentScope
from infrastructure.vector.in_memory_vector_store import InMemoryVectorStore
from infrastructure.vector.qdrant_vector_store import QdrantVectorStore

TENANT = UUID("11111111-1111-1111-1111-111111111111")
OTHER = UUID("33333333-3333-3333-3333-333333333333")
NAME = "qos_tenant_11111111111111111111111111111111"
DOC = "ged-document-d1"
V1, V2 = "ged-v1", "ged-v2"


# ---------- la portée ----------

@pytest.mark.parametrize(
    "kwargs",
    [
        {},
        {"document": "  "},
        {"document": DOC, "source_id": V1},
        {"source_id": V1, "keep_source_id": V2},
        {"keep_source_id": V2},
    ],
)
def test_a_scope_naming_neither_or_both_is_refused(kwargs):
    # Un filtre vide sélectionnerait la collection entière.
    with pytest.raises(ValueError):
        FragmentScope(**kwargs)


def test_a_scope_is_trimmed():
    scope = FragmentScope(document=f" {DOC} ", keep_source_id=f" {V2} ")
    assert (scope.document, scope.source_id, scope.keep_source_id) == (DOC, "", V2)


# ---------- adaptateur en mémoire ----------

def _frag(tenant: UUID, source_id: str, n: int, document: str = DOC) -> RagDocument:
    return RagDocument(
        document_id=f"{source_id}#{n}",
        tenant_id=tenant,
        content="x",
        metadata={"source_id": source_id, "document": document},
        indexed_at=datetime(2026, 12, 18, tzinfo=timezone.utc),
    )


def _ids(store: InMemoryVectorStore, tenant: UUID) -> list[str]:
    return sorted(d.document_id for d, _ in store.search(tenant, [1.0], top_k=50, min_score=0.0))


def _seeded() -> InMemoryVectorStore:
    store = InMemoryVectorStore()
    for tenant in (TENANT, OTHER):
        for source in (V1, V2):
            for n in range(2):
                store.seed(tenant, _frag(tenant, source, n), [1.0])
        store.seed(tenant, _frag(tenant, "ged-w1", 0, document="ged-document-d2"), [1.0])
    return store


def test_memory_purges_earlier_versions_of_the_document_only_in_the_tenant():
    store = _seeded()
    store.delete_fragments(TENANT, FragmentScope(document=DOC, keep_source_id=V2))

    assert _ids(store, TENANT) == ["ged-v2#0", "ged-v2#1", "ged-w1#0"]
    assert len(_ids(store, OTHER)) == 5


def test_memory_purges_one_version():
    store = _seeded()
    store.delete_fragments(TENANT, FragmentScope(source_id=V1))
    assert _ids(store, TENANT) == ["ged-v2#0", "ged-v2#1", "ged-w1#0"]


def test_memory_purges_a_whole_document():
    store = _seeded()
    store.delete_fragments(TENANT, FragmentScope(document=DOC))
    assert _ids(store, TENANT) == ["ged-w1#0"]


def test_memory_purge_of_an_unknown_tenant_is_a_no_op():
    store = InMemoryVectorStore()
    store.delete_fragments(TENANT, FragmentScope(source_id=V1))
    assert _ids(store, TENANT) == []


# ---------- adaptateur Qdrant ----------

class _Client:
    def __init__(self, exists: bool = True, fail: bool = False) -> None:
        self.exists = exists
        self.fail = fail
        self.deletes: list[dict] = []

    def collection_exists(self, name: str) -> bool:
        return self.exists

    def delete(self, **kwargs: object) -> None:
        if self.fail:
            raise ConnectionError("refused")
        self.deletes.append(kwargs)


def _conditions(conditions) -> list[tuple[str, str]]:  # noqa: ANN001
    return [(c.key, c.match.value) for c in conditions or []]


def test_qdrant_purges_earlier_versions_by_payload_filter_in_the_tenant_collection():
    client = _Client()
    QdrantVectorStore(client=client).delete_fragments(
        TENANT, FragmentScope(document=DOC, keep_source_id=V2)
    )

    [call] = client.deletes
    assert call["collection_name"] == NAME
    assert call["wait"] is True
    selected = call["points_selector"].filter
    assert _conditions(selected.must) == [("document", DOC)]
    assert _conditions(selected.must_not) == [("source_id", V2)]


def test_qdrant_purges_a_whole_document_without_exception():
    client = _Client()
    QdrantVectorStore(client=client).delete_fragments(TENANT, FragmentScope(document=DOC))
    selected = client.deletes[0]["points_selector"].filter
    assert _conditions(selected.must) == [("document", DOC)]
    assert selected.must_not is None


def test_qdrant_purges_one_version():
    client = _Client()
    QdrantVectorStore(client=client).delete_fragments(TENANT, FragmentScope(source_id=V1))
    selected = client.deletes[0]["points_selector"].filter
    assert _conditions(selected.must) == [("source_id", V1)]
    assert selected.must_not is None


def test_qdrant_missing_collection_is_a_no_op():
    client = _Client(exists=False)
    QdrantVectorStore(client=client).delete_fragments(TENANT, FragmentScope(source_id=V1))
    assert client.deletes == []


def test_qdrant_failure_is_reported_not_swallowed():
    with pytest.raises(VectorStoreUnavailableError, match="ConnectionError"):
        QdrantVectorStore(client=_Client(fail=True)).delete_fragments(
            TENANT, FragmentScope(source_id=V1)
        )


def test_qdrant_without_client_purges_the_in_memory_fallback():
    store = QdrantVectorStore(client=_Client())
    store._client = None
    store.upsert(TENANT, [_frag(TENANT, V1, 0), _frag(TENANT, V2, 0)], [[1.0], [1.0]])

    store.delete_fragments(TENANT, FragmentScope(document=DOC, keep_source_id=V2))

    hits = store.search(TENANT, [1.0], top_k=5, min_score=0.0)
    assert [d.document_id for d, _ in hits] == ["ged-v2#0"]
