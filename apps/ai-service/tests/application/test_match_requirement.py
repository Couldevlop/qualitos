"""Reciprocal matching of a requirement across standards (ADR 0183)."""
from __future__ import annotations

import importlib
import json
import os

import pytest

os.environ["QOS_DEV_AUTH"] = "true"

from fastapi.testclient import TestClient  # noqa: E402

from application.usecase.rank_requirements import RankRequirementsUseCase  # noqa: E402
from domain.model.errors import ProviderUnavailableError  # noqa: E402
from domain.port.embedder import Embedder  # noqa: E402
from infrastructure.guardrails import HeuristicPiiFilter  # noqa: E402
from presentation.app import create_app  # noqa: E402
from presentation.container import Container  # noqa: E402

URL = "/v1/ai/standards/match-requirement"
HEADERS = {
    "X-Dev-Claims": json.dumps(
        {
            "sub": "22222222-2222-2222-2222-222222222222",
            "tid": "11111111-1111-1111-1111-111111111111",
            "roles": ["quality_manager"],
        }
    )
}
VECTORS = {
    "Compétences": [1.0, 0.0],
    "Achats": [0.0, 1.0],
    "Compétences SST": [0.9, 0.1],
    "Fournisseurs": [0.2, 0.9],
}
OWN = [("skills", "Compétences"), ("buying", "Achats")]


class _Embedder(Embedder):
    def embed(self, texts: list[str]) -> list[list[float]]:
        return [VECTORS[t] for t in texts]

    def dimension(self) -> int:
        return 2


class _DownEmbedder(_Embedder):
    def embed(self, texts: list[str]) -> list[list[float]]:
        raise ProviderUnavailableError("ollama down")


def _use_case() -> RankRequirementsUseCase:
    return RankRequirementsUseCase(_Embedder(), _Embedder(), HeuristicPiiFilter())


def test_a_reciprocal_pair_is_kept() -> None:
    others = {"ohs": [("s", "Compétences SST"), ("f", "Fournisseurs")]}
    assert _use_case().match("skills", OWN, others) == {"ohs": "s"}


def test_the_closest_of_an_unrelated_standard_is_dropped() -> None:
    # "Fournisseurs" is the closest it has, but "Achats" is closer to it than "Compétences".
    assert _use_case().match("skills", OWN, {"supply": [("f", "Fournisseurs")]}) == {}


def test_an_empty_standard_matches_nothing() -> None:
    assert _use_case().match("skills", OWN, {"empty": []}) == {}


def test_the_reference_must_belong_to_its_standard() -> None:
    with pytest.raises(ValueError, match="reference"):
        _use_case().match("unknown", OWN, {"ohs": [("s", "Compétences SST")]})
    with pytest.raises(ValueError, match="reference"):
        _use_case().match("skills", [], {"ohs": [("s", "Compétences SST")]})


def _client(monkeypatch: pytest.MonkeyPatch, embedder: Embedder) -> TestClient:
    router = importlib.import_module("presentation.routers.standards_router")
    monkeypatch.setattr(router, "_container", Container.build_default({"embedder": embedder}))
    return TestClient(create_app())


def _body(key: str = "skills") -> dict:
    return {
        "key": key,
        "requirements": [{"key": k, "text": t} for k, t in OWN],
        "others": [{"key": "ohs", "requirements": [{"key": "s", "text": "Compétences SST"}]}],
    }


def test_the_endpoint_returns_the_matches(monkeypatch: pytest.MonkeyPatch) -> None:
    response = _client(monkeypatch, _Embedder()).post(URL, json=_body(), headers=HEADERS)
    assert response.status_code == 200
    assert response.json() == {"matches": [{"standard": "ohs", "requirement": "s"}]}


def test_the_endpoint_reports_refusals_and_outages(monkeypatch: pytest.MonkeyPatch) -> None:
    client = _client(monkeypatch, _Embedder())
    assert client.post(URL, json=_body()).status_code == 401
    assert client.post(URL, json=_body("unknown"), headers=HEADERS).status_code == 422
    six = {**_body(), "others": _body()["others"] * 6}
    assert client.post(URL, json=six, headers=HEADERS).status_code == 422
    down = _client(monkeypatch, _DownEmbedder())
    assert down.post(URL, json=_body(), headers=HEADERS).status_code == 503
