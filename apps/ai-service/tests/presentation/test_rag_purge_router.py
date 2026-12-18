"""POST /v1/ai/rag/purge — purge des fragments remplacés, dans le corpus du jeton."""
from __future__ import annotations

import importlib
import json
import os
from uuid import UUID

os.environ["QOS_DEV_AUTH"] = "true"

from fastapi.testclient import TestClient  # noqa: E402

from domain.model.errors import VectorStoreUnavailableError  # noqa: E402
from domain.port.vector_store import FragmentScope  # noqa: E402
from presentation.app import create_app  # noqa: E402

rag_router = importlib.import_module("presentation.routers.rag_router")

TENANT = "11111111-1111-1111-1111-111111111111"
OTHER = "33333333-3333-3333-3333-333333333333"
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
    def __init__(self, failure: Exception | None = None) -> None:
        self.failure = failure
        self.calls: list[tuple[UUID, FragmentScope]] = []

    def purge(self, user, scope):  # noqa: ANN001
        self.calls.append((user.tenant.tenant_id, scope))
        if self.failure:
            raise self.failure


def _patch(monkeypatch, failure: Exception | None = None) -> _Ingest:
    ingest = _Ingest(failure)

    class _Fake:
        def rag_ingest(self) -> _Ingest:
            return ingest

    monkeypatch.setattr(rag_router, "_container", _Fake())
    return ingest


def test_purges_in_the_token_tenant_collection(monkeypatch):
    ingest = _patch(monkeypatch)
    with TestClient(create_app()) as client:
        r = client.post(
            "/v1/ai/rag/purge",
            headers=_header(),
            json={"document": "ged-document-d1", "keep_source_id": "ged-v2"},
        )

    assert r.status_code == 200
    assert r.json() == {"purged": True}
    assert ingest.calls == [
        (UUID(TENANT), FragmentScope(document="ged-document-d1", keep_source_id="ged-v2"))
    ]


def test_a_tenant_in_the_body_is_ignored(monkeypatch):
    ingest = _patch(monkeypatch)
    with TestClient(create_app()) as client:
        r = client.post(
            "/v1/ai/rag/purge",
            headers=_header(),
            json={"source_id": "ged-v1", "tenant_id": OTHER},
        )

    assert r.status_code == 200
    assert [t for t, _ in ingest.calls] == [UUID(TENANT)]


def test_an_empty_scope_is_refused_and_nothing_is_purged(monkeypatch):
    ingest = _patch(monkeypatch)
    with TestClient(create_app()) as client:
        r = client.post("/v1/ai/rag/purge", headers=_header(), json={})

    assert r.status_code == 400
    assert ingest.calls == []


def test_store_failure_answers_503(monkeypatch):
    _patch(monkeypatch, VectorStoreUnavailableError("Qdrant refused"))
    with TestClient(create_app()) as client:
        r = client.post("/v1/ai/rag/purge", headers=_header(), json={"source_id": "ged-v1"})

    assert r.status_code == 503


def test_a_tenant_user_even_admin_is_refused_and_nothing_is_purged(monkeypatch):
    ingest = _patch(monkeypatch)
    with TestClient(create_app()) as client:
        r = client.post(
            "/v1/ai/rag/purge",
            headers=_user_header(),
            json={"document": "ged-document-d1", "keep_source_id": "ged-v2"},
        )

    assert r.status_code == 403
    assert ingest.calls == []


def test_a_tenant_user_is_refused_before_the_scope_is_checked(monkeypatch):
    ingest = _patch(monkeypatch)
    with TestClient(create_app()) as client:
        r = client.post("/v1/ai/rag/purge", headers=_user_header(), json={})

    assert r.status_code == 403
    assert ingest.calls == []


def test_requires_authentication(monkeypatch):
    ingest = _patch(monkeypatch)
    with TestClient(create_app()) as client:
        r = client.post("/v1/ai/rag/purge", json={"source_id": "ged-v1"})

    assert r.status_code == 401
    assert ingest.calls == []
