"""Port de recherche web (ADR 0167)."""
from __future__ import annotations

from typing import Protocol

from domain.model.websearch import RawWebResult


class WebSearchPort(Protocol):
    """Interroge un moteur et rend ses résultats BRUTS, sans jamais ouvrir les pages.

    :raises WebSearchUnavailableError: moteur non configuré, injoignable ou réponse illisible.
    """

    def search(self, query: str, max_results: int) -> list[RawWebResult]:
        ...  # pragma: no cover
