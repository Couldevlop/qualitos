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
    def __init__(self, results=None, error=None):
        self.calls: list[tuple[str, int]] = []
        self._results = results or []
        self._error = error

    def search(self, query, max_results):
        self.calls.append((query, max_results))
        if self._error:
            raise self._error
        return self._results


CRIT = ProcedureSearchCriteria("MAI", "MAI-1", "INDUSTRIE", "SUPPORT", ("ISO_9001",))


def test_query_comes_from_criteria_and_results_are_sanitized(user_context):
    port = _FakePort([RawWebResult("<b>A</b>", "https://a.fr", "s"),
                      RawWebResult("B", "javascript:x", "s")])
    res = ProcedureWebSearchUseCase(port).execute(user_context, CRIT, 5)
    assert port.calls == [
        ("procédure Maintenance préventive Maintenance ISO 9001 Industrie manufacturière", 5)]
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
