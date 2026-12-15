"""QdrantVectorStore.delete_collection — l'effacement n'est rendu que vérifié."""
from __future__ import annotations

from uuid import UUID

import pytest

from domain.model.errors import VectorStoreUnavailableError
from infrastructure.vector.qdrant_vector_store import QdrantVectorStore

TENANT = UUID("11111111-1111-1111-1111-111111111111")
NAME = "qos_tenant_11111111111111111111111111111111"


class _Client:
    def __init__(self, exists: bool, survives: bool = False, fail: bool = False) -> None:
        self.exists = exists
        self.survives = survives
        self.fail = fail
        self.deleted: list[str] = []

    def collection_exists(self, name: str) -> bool:
        if self.fail:
            raise ConnectionError("refused")
        return self.exists

    def delete_collection(self, name: str) -> None:
        self.deleted.append(name)
        if not self.survives:
            self.exists = False


def test_existing_collection_is_deleted_and_checked_gone():
    client = _Client(exists=True)
    erasure = QdrantVectorStore(client=client).delete_collection(TENANT)

    assert erasure.collection == NAME
    assert erasure.existed is True
    assert client.deleted == [NAME]


def test_absent_collection_is_reported_as_absent_without_delete_call():
    client = _Client(exists=False)
    erasure = QdrantVectorStore(client=client).delete_collection(TENANT)

    assert erasure.existed is False
    assert client.deleted == []


def test_collection_still_present_after_delete_raises():
    with pytest.raises(VectorStoreUnavailableError, match="still exists"):
        QdrantVectorStore(client=_Client(exists=True, survives=True)).delete_collection(TENANT)


def test_server_failure_raises_instead_of_being_swallowed():
    with pytest.raises(VectorStoreUnavailableError, match="ConnectionError"):
        QdrantVectorStore(client=_Client(exists=True, fail=True)).delete_collection(TENANT)


def test_no_client_cannot_confirm_anything():
    store = QdrantVectorStore(client=_Client(exists=True))
    store._client = None  # client unreachable at construction
    with pytest.raises(VectorStoreUnavailableError, match="unavailable"):
        store.delete_collection(TENANT)
