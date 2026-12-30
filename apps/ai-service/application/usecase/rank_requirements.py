"""Use case: rank a standard's requirements by proximity to a document (ADR 0181).

No language model is called: the title and opening of the document are compared
with each requirement by their embeddings. The order is a reading aid for the
person who files the evidence. It is not a confidence, and no threshold separates
a relevant document from an unrelated one: the scores measured overlap.
"""
from __future__ import annotations

import math
from dataclasses import dataclass

from domain.port.embedder import Embedder
from domain.port.pii_filter import PiiFilter


@dataclass(frozen=True, slots=True)
class RankedRequirement:
    key: str
    score: float


class RankRequirementsUseCase:
    """Embeds the document opening and the requirements, then sorts by cosine."""

    def __init__(
        self,
        document_embedder: Embedder,
        requirement_embedder: Embedder,
        pii_filter: PiiFilter,
    ) -> None:
        self._documents = document_embedder
        self._requirements = requirement_embedder
        self._pii = pii_filter

    def execute(
        self, document: str, requirements: list[tuple[str, str]], limit: int
    ) -> list[RankedRequirement]:
        redacted = self._pii.redact(document).redacted_text
        if not redacted.strip():
            return []
        vectors = self._requirements.embed([text for _, text in requirements])
        reference = self._documents.embed([redacted])[0]
        ranked = [
            RankedRequirement(key, _cosine(reference, vector))
            for (key, _), vector in zip(requirements, vectors, strict=True)
        ]
        # Python's sort is stable: equal scores keep the order of the standard.
        ranked.sort(key=lambda r: r.score, reverse=True)
        return ranked[:limit]


    def match(
        self,
        key: str,
        requirements: list[tuple[str, str]],
        others: dict[str, list[tuple[str, str]]],
    ) -> dict[str, str]:
        """Requirement of each other standard that shares this one's subject (ADR 0183).

        A closest requirement always exists, even in an unrelated standard. A pair is
        kept only when it is reciprocal: each one is the closest to the other within
        its own standard.
        """
        own = self._vectors(requirements)
        if key not in own:
            raise ValueError("the reference requirement is not part of its standard")
        matches: dict[str, str] = {}
        for standard, candidates in others.items():
            vectors = self._vectors(candidates)
            nearest = _nearest(own[key], vectors)
            if nearest is not None and _nearest(vectors[nearest], own) == key:
                matches[standard] = nearest
        return matches

    def _vectors(self, requirements: list[tuple[str, str]]) -> dict[str, list[float]]:
        if not requirements:
            return {}
        vectors = self._requirements.embed([text for _, text in requirements])
        return {k: v for (k, _), v in zip(requirements, vectors, strict=True)}


def _nearest(reference: list[float], vectors: dict[str, list[float]]) -> str | None:
    # max() keeps the first of equal scores: the order of the standard decides.
    return max(vectors, key=lambda k: _cosine(reference, vectors[k]), default=None)


def _cosine(a: list[float], b: list[float]) -> float:
    norm = math.sqrt(sum(x * x for x in a) * sum(y * y for y in b))
    return sum(x * y for x, y in zip(a, b, strict=True)) / norm if norm else 0.0
