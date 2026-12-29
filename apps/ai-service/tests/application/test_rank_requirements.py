"""Ranking a standard's requirements by proximity (ADR 0181)."""
from __future__ import annotations

import pytest

from application.usecase.rank_requirements import RankRequirementsUseCase
from domain.model.errors import ProviderUnavailableError
from domain.port.embedder import Embedder
from infrastructure.guardrails import HeuristicPiiFilter
from infrastructure.vector.caching_embedder import CachingEmbedder

VECTORS = {
    "Traçabilité des lots": [1.0, 0.0],
    "Identification et traçabilité": [0.9, 0.1],
    "Achats": [0.0, 1.0],
    "Audit interne": [0.5, 0.5],
    "Vide": [0.0, 0.0],
}


class _Embedder(Embedder):
    def __init__(self) -> None:
        self.calls: list[list[str]] = []

    def embed(self, texts: list[str]) -> list[list[float]]:
        self.calls.append(texts)
        return [VECTORS.get(t, [1.0, 1.0]) for t in texts]

    def dimension(self) -> int:
        return 2


REQUIREMENTS = [
    ("achats", "Achats"),
    ("tracabilite", "Identification et traçabilité"),
    ("audit", "Audit interne"),
    ("vide", "Vide"),
]


def _use_case(inner: _Embedder) -> RankRequirementsUseCase:
    return RankRequirementsUseCase(inner, CachingEmbedder(inner), HeuristicPiiFilter())


def test_closest_requirements_come_first_and_are_limited() -> None:
    ranked = _use_case(_Embedder()).execute("Traçabilité des lots", REQUIREMENTS, 2)
    assert [r.key for r in ranked] == ["tracabilite", "audit"]
    assert ranked[0].score > ranked[1].score


def test_a_null_vector_ranks_without_failing() -> None:
    ranked = _use_case(_Embedder()).execute("Traçabilité des lots", REQUIREMENTS, 4)
    assert ranked[-1].score == 0.0


def test_personal_data_never_reaches_the_embedder() -> None:
    inner = _Embedder()
    _use_case(inner).execute("Contact jean@exemple.fr", REQUIREMENTS, 1)
    assert "jean@exemple.fr" not in inner.calls[-1][0]


def test_a_blank_document_ranks_nothing() -> None:
    inner = _Embedder()
    assert _use_case(inner).execute("   ", REQUIREMENTS, 3) == []
    assert inner.calls == []


def test_requirement_vectors_are_computed_once() -> None:
    inner = _Embedder()
    use_case = _use_case(inner)
    use_case.execute("Traçabilité des lots", REQUIREMENTS, 1)
    use_case.execute("Achats", REQUIREMENTS, 1)
    assert [len(c) for c in inner.calls] == [4, 1, 1]


def test_cache_is_bounded_and_evicts_the_least_recently_used() -> None:
    inner = _Embedder()
    cache = CachingEmbedder(inner, capacity=2)
    cache.embed(["Achats", "Vide"])
    cache.embed(["Achats"])
    cache.embed(["Audit interne"])
    cache.embed(["Achats"])
    assert len(inner.calls) == 2
    cache.embed(["Vide"])
    assert inner.calls[-1] == ["Vide"]
    assert cache.dimension() == 2


def test_repeated_texts_and_batches_beyond_capacity_stay_aligned() -> None:
    inner = _Embedder()
    cache = CachingEmbedder(inner, capacity=1)
    assert cache.embed(["Achats", "Vide", "Achats"]) == [[0.0, 1.0], [0.0, 0.0], [0.0, 1.0]]
    assert inner.calls == [["Achats", "Vide"]]


def test_a_failed_computation_is_not_cached() -> None:
    class _Down(_Embedder):
        def embed(self, texts: list[str]) -> list[list[float]]:
            super().embed(texts)
            raise ProviderUnavailableError("down")

    inner = _Down()
    cache = CachingEmbedder(inner)
    for _ in range(2):
        with pytest.raises(ProviderUnavailableError):
            cache.embed(["Achats"])
    assert len(inner.calls) == 2
