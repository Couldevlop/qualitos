"""Cas d'usage de recherche web d'appui aux procédures (ADR 0167)."""
from __future__ import annotations

import pytest

from application.usecase.procedure_web_search import ProcedureWebSearchUseCase
from domain.model.websearch import (
    ProcedureSearchCriteria,
    RawWebResult,
    WebSearchUnavailableError,
)


class _FakePort:
    def __init__(self, results=None, error=None, by_query=None):
        self.calls: list[tuple[str, int]] = []
        self._results = results or []
        self._error = error
        # Requête -> résultats, ou exception à lever pour cette requête seule.
        self._by_query = by_query or {}

    def search(self, query, max_results):
        self.calls.append((query, max_results))
        if self._error:
            raise self._error
        answer = self._by_query.get(query, self._results)
        if isinstance(answer, Exception):
            raise answer
        return answer


CRIT = ProcedureSearchCriteria("MAI", "MAI-1", "INDUSTRIE", "SUPPORT", ("ISO_9001",))


def test_query_comes_from_criteria_and_results_are_sanitized(user_context):
    port = _FakePort([RawWebResult("<b>A</b>", "https://a.fr", "s"),
                      RawWebResult("B", "javascript:x", "s")])
    res = ProcedureWebSearchUseCase(port).execute(user_context, CRIT, 5)
    assert port.calls == [
        ("procédure Maintenance préventive Maintenance ISO 9001 Industrie manufacturière", 5),
        ("ISO 9001", 5)]
    assert res.query == port.calls[0][0]
    assert [(r.title, r.url) for r in res.results] == [("A", "https://a.fr")]


@pytest.mark.parametrize("asked,expected", [(0, 1), (3, 3), (50, 8)])
def test_max_results_is_bounded(user_context, asked, expected):
    port = _FakePort([RawWebResult(f"T{i}", f"https://x{i}.fr", "") for i in range(20)])
    res = ProcedureWebSearchUseCase(port).execute(user_context, CRIT, asked)
    assert port.calls[0][1] == expected and len(res.results) == expected


def test_unavailable_engine_propagates(user_context):
    port = _FakePort(error=WebSearchUnavailableError("indisponible"))
    with pytest.raises(WebSearchUnavailableError):
        ProcedureWebSearchUseCase(port).execute(user_context, CRIT, 5)


def test_nothing_of_the_query_or_results_is_logged(user_context, caplog):
    port = _FakePort([RawWebResult("Secret titre", "https://a.fr", "extrait")])
    with caplog.at_level("INFO"):
        ProcedureWebSearchUseCase(port).execute(user_context, CRIT, 5)
    text = caplog.text
    assert "Secret titre" not in text and "Maintenance" not in text and "a.fr" not in text
    assert "ISO 9001" not in text
    assert "requetes=2 echecs=0 retenus=1" in text


LONG = "procédure Maintenance préventive Maintenance ISO 9001 Industrie manufacturière"


def _raw(prefix, n):
    return [RawWebResult(f"{prefix}{i}", f"https://{prefix}{i}.fr", "") for i in range(n)]


def test_no_referential_means_a_single_request(user_context):
    crit = ProcedureSearchCriteria("MAI", "MAI-1", "INDUSTRIE", "SUPPORT", ())
    port = _FakePort(_raw("a", 2))
    ProcedureWebSearchUseCase(port).execute(user_context, crit, 5)
    assert [q for q, _ in port.calls] == [
        "procédure Maintenance préventive Maintenance Industrie manufacturière"]


def test_the_short_request_fills_an_empty_long_one(user_context):
    wiki = [RawWebResult("ISO 9001", "https://fr.wikipedia.org/wiki/ISO_9001", "norme")]
    port = _FakePort(by_query={LONG: [], "ISO 9001": wiki})
    res = ProcedureWebSearchUseCase(port).execute(user_context, CRIT, 5)
    assert [r.url for r in res.results] == ["https://fr.wikipedia.org/wiki/ISO_9001"]


def test_results_alternate_long_first_and_are_deduplicated_under_the_cap(user_context):
    shared = RawWebResult("Commun", "https://commun.fr", "")
    port = _FakePort(by_query={LONG: [shared, *_raw("l", 4)], "ISO 9001": [shared, *_raw("c", 4)]})
    res = ProcedureWebSearchUseCase(port).execute(user_context, CRIT, 5)
    assert [r.url for r in res.results] == [
        "https://commun.fr", "https://l0.fr", "https://c0.fr", "https://l1.fr", "https://c1.fr"]


def test_one_failed_request_does_not_hide_the_other(user_context, caplog):
    wiki = [RawWebResult("ISO 9001", "https://fr.wikipedia.org/wiki/ISO_9001", "")]
    port = _FakePort(by_query={LONG: WebSearchUnavailableError("x"), "ISO 9001": wiki})
    with caplog.at_level("INFO"):
        res = ProcedureWebSearchUseCase(port).execute(user_context, CRIT, 5)
    assert len(res.results) == 1
    assert "requetes=2 echecs=1 retenus=1" in caplog.text


def test_the_short_request_alone_failing_keeps_the_long_results(user_context):
    port = _FakePort(by_query={LONG: _raw("l", 2), "ISO 9001": WebSearchUnavailableError("x")})
    res = ProcedureWebSearchUseCase(port).execute(user_context, CRIT, 5)
    assert [r.url for r in res.results] == ["https://l0.fr", "https://l1.fr"]
