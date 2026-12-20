"""Recherche web d'appui à la rédaction d'une procédure (ADR 0167)."""
from __future__ import annotations

import logging
from dataclasses import dataclass

from domain.model.tenant import UserContext
from domain.model.websearch import (
    MAX_RESULTS,
    ProcedureSearchCriteria,
    RawWebResult,
    WebResult,
    WebSearchUnavailableError,
)
from domain.port.web_search import WebSearchPort
from domain.service.web_result_sanitizer import sanitize

_log = logging.getLogger(__name__)


@dataclass(frozen=True)
class ProcedureWebSearchResult:
    query: str
    results: list[WebResult]


class ProcedureWebSearchUseCase:
    """Construit les requêtes depuis les listes fermées, interroge, assainit.

    Deux requêtes au plus : la requête complète des critères, puis, si un
    référentiel est choisi, la requête courte de ce seul référentiel (un moteur
    généraliste ne rend souvent rien à la première). Leurs résultats sont
    alternés, la requête complète d'abord, pour qu'aucune ne masque l'autre sous
    le plafond ; l'assainissement dédoublonne par adresse et applique le plafond.
    Une requête en échec n'empêche pas l'autre de servir ; l'échec de toutes rend
    le moteur indisponible.

    Ni les requêtes ni les résultats ne sont journalisés : seuls le client, le
    nombre de requêtes, d'échecs et de résultats retenus le sont.
    """

    def __init__(self, port: WebSearchPort) -> None:
        self._port = port

    def execute(
        self, user: UserContext, criteria: ProcedureSearchCriteria, max_results: int
    ) -> ProcedureWebSearchResult:
        limit = max(1, min(max_results, MAX_RESULTS))
        query = criteria.query()
        queries = [query]
        short = criteria.short_query()
        if short is not None and short != query:
            queries.append(short)
        batches: list[list[RawWebResult]] = []
        failure: WebSearchUnavailableError | None = None
        for q in queries:
            try:
                batches.append(self._port.search(q, limit))
            except WebSearchUnavailableError as exc:
                failure = exc
        if not batches and failure is not None:
            raise failure
        results = sanitize(_interleave(batches), limit)
        _log.info(
            "recherche web procédure tenant=%s requetes=%d echecs=%d retenus=%d corr=%s",
            user.tenant.tenant_id, len(queries), len(queries) - len(batches), len(results),
            user.correlation_id,
        )
        return ProcedureWebSearchResult(query=query, results=results)


def _interleave(batches: list[list[RawWebResult]]) -> list[RawWebResult]:
    """Un résultat de chaque lot à tour de rôle, dans l'ordre des lots."""
    out: list[RawWebResult] = []
    for i in range(max((len(b) for b in batches), default=0)):
        out.extend(b[i] for b in batches if i < len(b))
    return out
