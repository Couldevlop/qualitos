"""DELETE /v1/ai/rag/collection — effacement du corpus du tenant (fin de contrat)."""
from __future__ import annotations

import importlib
import json
import os
from uuid import UUID

os.environ["QOS_DEV_AUTH"] = "true"

from fastapi.testclient import TestClient  # noqa: E402

from domain.model.errors import VectorStoreUnavailableError  # noqa: E402
from domain.port.vector_store import CollectionErasure  # noqa: E402
from presentation.app import create_app  # noqa: E402

rag_router = importlib.import_module("presentation.routers.rag_router")

TENANT = "11111111-1111-1111-1111-111111111111"
USER = "22222222-2222-2222-2222-222222222222"


def _header() -> dict[str, str]:
    return {
        "X-Dev-Claims": json.dumps(
            {"sub": USER, "tid": TENANT, "roles": [], "service_client": True}
        )
    }


def _user_header() -> dict[str, str]:
    return {
        "X-Dev-Claims": json.dumps(
            {"sub": USER, "tid": TENANT, "roles": ["admin_tenant", "admin", "super_admin"]}
        )
    }


class _Ingest:
    def __init__(self, outcome: object) -> None:
        self.outcome = outcome
        self.tenants: list[UUID] = []

    def forget_tenant(self, user):  # noqa: ANN001
        self.tenants.append(user.tenant.tenant_id)
        if isinstance(self.outcome, Exception):
            raise self.outcome
        return self.outcome


def _patch(monkeypatch, outcome: object) -> _Ingest:
    ingest = _Ingest(outcome)

    class _Fake:
        def rag_ingest(self) -> _Ingest:
            return ingest

    monkeypatch.setattr(rag_router, "_container", _Fake())
    return ingest


def test_erases_the_collection_of_the_token_tenant(monkeypatch):
    ingest = _patch(monkeypatch, CollectionErasure(collection="qos_tenant_x", existed=True))
    with TestClient(create_app()) as client:
        r = client.delete("/v1/ai/rag/collection", headers=_header())

    assert r.status_code == 200
    assert r.json() == {"collection": "qos_tenant_x", "deleted": True, "existed": True}
    assert ingest.tenants == [UUID(TENANT)]


def test_unconfirmed_erasure_answers_503(monkeypatch):
    _patch(monkeypatch, VectorStoreUnavailableError("Qdrant collection still exists"))
    with TestClient(create_app()) as client:
        r = client.delete("/v1/ai/rag/collection", headers=_header())

    assert r.status_code == 503
    assert "still exists" in r.json()["detail"]


def test_requires_authentication(monkeypatch):
    ingest = _patch(monkeypatch, CollectionErasure(collection="c", existed=False))
    with TestClient(create_app()) as client:
        r = client.delete("/v1/ai/rag/collection")

    assert r.status_code == 401
    assert ingest.tenants == []


def test_a_tenant_user_even_admin_is_refused_and_nothing_is_erased(monkeypatch):
    ingest = _patch(monkeypatch, CollectionErasure(collection="c", existed=True))
    with TestClient(create_app()) as client:
        r = client.delete("/v1/ai/rag/collection", headers=_user_header())

    assert r.status_code == 403
    assert ingest.tenants == []
