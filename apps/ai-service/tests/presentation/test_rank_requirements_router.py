"""End-to-end tests for POST /v1/ai/standards/rank-requirements (ADR 0181)."""
from __future__ import annotations

import importlib
import json
import os

import pytest

os.environ["QOS_DEV_AUTH"] = "true"

from fastapi.testclient import TestClient  # noqa: E402

from domain.model.errors import ProviderUnavailableError  # noqa: E402
from domain.port.embedder import Embedder  # noqa: E402
from presentation.app import create_app  # noqa: E402
from presentation.container import Container  # noqa: E402

URL = "/v1/ai/standards/rank-requirements"
HEADERS = {
    "X-Dev-Claims": json.dumps(
        {
            "sub": "22222222-2222-2222-2222-222222222222",
            "tid": "11111111-1111-1111-1111-111111111111",
            "roles": ["quality_manager"],
        }
    )
}
BODY = {
    "document": "Audit interne",
    "requirements": [
        {"key": "a", "text": "Achats"},
        {"key": "b", "text": "Audit interne"},
    ],
    "limit": 1,
}


class _TopicEmbedder(Embedder):
    def embed(self, texts: list[str]) -> list[list[float]]:
        return [[1.0, 0.0] if t.startswith("Audit") else [0.0, 1.0] for t in texts]

    def dimension(self) -> int:
        return 2


class _DownEmbedder(_TopicEmbedder):
    def embed(self, texts: list[str]) -> list[list[float]]:
        raise ProviderUnavailableError("ollama down")


def _client(monkeypatch: pytest.MonkeyPatch, embedder: Embedder) -> TestClient:
    router = importlib.import_module("presentation.routers.standards_router")
    monkeypatch.setattr(router, "_container", Container.build_default({"embedder": embedder}))
    return TestClient(create_app())


def test_returns_the_closest_requirement(monkeypatch: pytest.MonkeyPatch) -> None:
    response = _client(monkeypatch, _TopicEmbedder()).post(URL, json=BODY, headers=HEADERS)
    assert response.status_code == 200
    assert response.json() == {"ranked": [{"key": "b", "score": 1.0}]}


def test_unavailable_embeddings_answer_503(monkeypatch: pytest.MonkeyPatch) -> None:
    response = _client(monkeypatch, _DownEmbedder()).post(URL, json=BODY, headers=HEADERS)
    assert response.status_code == 503


def test_requires_authentication_and_requirements(monkeypatch: pytest.MonkeyPatch) -> None:
    client = _client(monkeypatch, _TopicEmbedder())
    assert client.post(URL, json=BODY).status_code == 401
    empty = {**BODY, "requirements": []}
    assert client.post(URL, json=empty, headers=HEADERS).status_code == 422
