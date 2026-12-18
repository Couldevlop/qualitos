"""Recherche web d'appui à la rédaction d'une procédure (ADR 0167)."""
from __future__ import annotations

import logging
from dataclasses import dataclass

from domain.model.tenant import UserContext
from domain.model.websearch import MAX_RESULTS, ProcedureSearchCriteria, WebResult
from domain.port.web_search import WebSearchPort
from domain.service.web_result_sanitizer import sanitize

_log = logging.getLogger(__name__)


@dataclass(frozen=True)
class ProcedureWebSearchResult:
    query: str
    results: list[WebResult]


class ProcedureWebSearchUseCase:
    """Construit la requête depuis les listes fermées, interroge, assainit.

    Ni la requête ni les résultats ne sont journalisés : seuls le client et le
    nombre de résultats retenus le sont.
    """

    def __init__(self, port: WebSearchPort) -> None:
        self._port = port

    def execute(
        self, user: UserContext, criteria: ProcedureSearchCriteria, max_results: int
    ) -> ProcedureWebSearchResult:
        limit = max(1, min(max_results, MAX_RESULTS))
        query = criteria.query()
        raw = self._port.search(query, limit)
        results = sanitize(raw, limit)
        _log.info(
            "recherche web procédure tenant=%s retenus=%d corr=%s",
            user.tenant.tenant_id, len(results), user.correlation_id,
        )
        return ProcedureWebSearchResult(query=query, results=results)
