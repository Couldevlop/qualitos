"""QdrantVectorStore — identifiant de point accepté par Qdrant, clé lisible au payload."""
from __future__ import annotations

from datetime import datetime, timezone
from types import SimpleNamespace
from uuid import NAMESPACE_URL, UUID, uuid5

from domain.model.rag import RagDocument
from infrastructure.vector.qdrant_vector_store import (
    DOCUMENT_KEY,
    POINT_NAMESPACE,
    QdrantVectorStore,
    point_id,
)

TENANT = UUID("11111111-1111-1111-1111-111111111111")
VERSION = "ged-0b8f3c52-6a2e-4d4e-9d36-1f5f5c1f9a10"


class _Client:
    """Le strict nécessaire du client Qdrant, qui garde ce qu'il reçoit."""

    def __init__(self) -> None:
        self.points: list[object] = []
        self.created: list[str] = []

    def collection_exists(self, name: str) -> bool:
        return bool(self.created)

    def create_collection(self, collection_name: str, vectors_config: object) -> None:
        self.created.append(collection_name)

    def upsert(self, collection_name: str, points: list[object]) -> None:
        self.points.extend(points)

    def search(self, **_: object) -> list[object]:
        return [
            SimpleNamespace(id=p.id, payload=p.payload, score=0.9)  # type: ignore[attr-defined]
            for p in self.points
        ]


def _doc(key: str, metadata: dict[str, str] | None = None) -> RagDocument:
    return RagDocument(
        document_id=key,
        tenant_id=TENANT,
        content="Maîtrise des enregistrements",
        metadata={"title": "PR-QUA-001", **(metadata or {})},
        indexed_at=datetime(2026, 12, 18, tzinfo=timezone.utc),
    )


def test_point_id_is_a_uuid_qdrant_accepts():
    assert UUID(point_id(f"{VERSION}#0")).version == 5


def test_point_id_is_deterministic_so_reindexing_overwrites():
    assert point_id(f"{VERSION}#0") == point_id(f"{VERSION}#0")
    assert point_id(f"{VERSION}#0") == str(uuid5(POINT_NAMESPACE, f"{VERSION}#0"))
    # L'espace de noms est figé : le changer rendrait orphelins tous les points stockés.
    assert POINT_NAMESPACE == uuid5(NAMESPACE_URL, "https://qualitos.io/rag/point")


def test_fragments_never_collide():
    keys = [f"{VERSION}#{n}" for n in range(200)] + [
        "ged-0b8f3c52-6a2e-4d4e-9d36-1f5f5c1f9a11#1",
        "procedure-1#1",
    ]
    assert len({point_id(k) for k in keys}) == len(keys)
    # Un préfixe n'est pas une égalité : #1 et #11 restent deux points.
    assert point_id(f"{VERSION}#1") != point_id(f"{VERSION}#11")


def test_upsert_sends_the_uuid_and_keeps_the_readable_key_in_payload():
    client = _Client()
    store = QdrantVectorStore(client=client, dimension=2)

    store.upsert(TENANT, [_doc(f"{VERSION}#0"), _doc(f"{VERSION}#1")], [[1.0, 0.0], [0.0, 1.0]])

    ids = [p.id for p in client.points]  # type: ignore[attr-defined]
    assert ids == [point_id(f"{VERSION}#0"), point_id(f"{VERSION}#1")]
    assert [p.payload[DOCUMENT_KEY] for p in client.points] == [  # type: ignore[attr-defined]
        f"{VERSION}#0",
        f"{VERSION}#1",
    ]


def test_metadata_cannot_overwrite_the_readable_key():
    client = _Client()
    store = QdrantVectorStore(client=client, dimension=2)

    store.upsert(TENANT, [_doc(f"{VERSION}#0", {DOCUMENT_KEY: "forged"})], [[1.0, 0.0]])

    assert client.points[0].payload[DOCUMENT_KEY] == f"{VERSION}#0"  # type: ignore[attr-defined]


def test_search_gives_back_the_readable_key_not_the_uuid():
    client = _Client()
    store = QdrantVectorStore(client=client, dimension=2)
    store.upsert(TENANT, [_doc(f"{VERSION}#3")], [[1.0, 0.0]])

    [(doc, score)] = store.search(TENANT, [1.0, 0.0], top_k=5, min_score=0.0)

    assert doc.document_id == f"{VERSION}#3"
    assert DOCUMENT_KEY not in doc.metadata
    assert doc.metadata["title"] == "PR-QUA-001"
    assert score == 0.9


def test_search_falls_back_to_the_point_id_without_readable_key():
    client = _Client()
    client.created.append("x")
    client.points.append(SimpleNamespace(id="5", payload={"content": "c"}))
    store = QdrantVectorStore(client=client, dimension=2)

    [(doc, _)] = store.search(TENANT, [1.0, 0.0], top_k=5, min_score=0.0)

    assert doc.document_id == "5"
