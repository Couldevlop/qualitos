"""POST /v1/ai/rag/ingest — alimentation du corpus, réservée au client de service."""
from __future__ import annotations

import importlib
import json
import os
from uuid import UUID

os.environ["QOS_DEV_AUTH"] = "true"

from fastapi.testclient import TestClient  # noqa: E402

from application.usecase.rag_ingest import IngestResult  # noqa: E402
from presentation.app import create_app  # noqa: E402

rag_router = importlib.import_module("presentation.routers.rag_router")

TENANT = "11111111-1111-1111-1111-111111111111"
OTHER = "33333333-3333-3333-3333-333333333333"
USER = "22222222-2222-2222-2222-222222222222"

SOURCE = {
    "source_id": "ged-v1",
    "title": "PR-QUA-001",
    "content": "Maîtrise des enregistrements.",
    "origin": "qualitos.documents",
    "licence": "tenant-owned",
    "document": "ged-document-d1",
}


def _service_header() -> dict[str, str]:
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
    def __init__(self) -> None:
        self.calls: list[tuple[UUID, list]] = []

    def execute(self, user, sources):  # noqa: ANN001
        self.calls.append((user.tenant.tenant_id, sources))
        return IngestResult(len(sources), 1, 0)


def _patch(monkeypatch) -> _Ingest:
    ingest = _Ingest()

    class _Fake:
        def rag_ingest(self) -> _Ingest:
            return ingest

    monkeypatch.setattr(rag_router, "_container", _Fake())
    return ingest


def test_the_service_client_feeds_the_token_tenant_corpus(monkeypatch):
    ingest = _patch(monkeypatch)
    with TestClient(create_app()) as client:
        r = client.post(
            "/v1/ai/rag/ingest",
            headers=_service_header(),
            json={"sources": [SOURCE], "tenant_id": OTHER},
        )

    assert r.status_code == 200
    assert r.json() == {"documents_read": 1, "fragments_indexed": 1, "skipped_empty": 0}
    [(tenant, sources)] = ingest.calls
    assert tenant == UUID(TENANT)
    assert sources[0].source_id == "ged-v1"
    assert sources[0].document == "ged-document-d1"


def test_a_tenant_user_even_admin_is_refused_and_nothing_is_indexed(monkeypatch):
    ingest = _patch(monkeypatch)
    with TestClient(create_app()) as client:
        r = client.post("/v1/ai/rag/ingest", headers=_user_header(), json={"sources": [SOURCE]})

    assert r.status_code == 403
    assert ingest.calls == []


def test_an_unlicensed_source_is_refused_for_the_service_client(monkeypatch):
    ingest = _patch(monkeypatch)
    with TestClient(create_app()) as client:
        r = client.post(
            "/v1/ai/rag/ingest",
            headers=_service_header(),
            json={"sources": [{**SOURCE, "licence": "iso-copyright"}]},
        )

    assert r.status_code == 422
    assert ingest.calls == []


def test_an_invalid_source_is_a_bad_request(monkeypatch):
    ingest = _patch(monkeypatch)
    with TestClient(create_app()) as client:
        r = client.post(
            "/v1/ai/rag/ingest",
            headers=_service_header(),
            json={"sources": [{**SOURCE, "content": "   "}]},
        )

    assert r.status_code == 400
    assert ingest.calls == []


def test_requires_authentication(monkeypatch):
    ingest = _patch(monkeypatch)
    with TestClient(create_app()) as client:
        r = client.post("/v1/ai/rag/ingest", json={"sources": [SOURCE]})

    assert r.status_code == 401
    assert ingest.calls == []
