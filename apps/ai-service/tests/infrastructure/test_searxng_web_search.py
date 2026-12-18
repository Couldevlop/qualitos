"""Adaptateur SearXNG : une seule requête sortante, aucune page ouverte (ADR 0167)."""
from __future__ import annotations

import httpx
import pytest

from domain.model.websearch import WebSearchUnavailableError
from infrastructure.websearch import SearxngWebSearch, UnconfiguredWebSearch


def _client(handler):
    seen: list[httpx.Request] = []

    def _h(request: httpx.Request) -> httpx.Response:
        seen.append(request)
        return handler(request)

    return SearxngWebSearch("http://searxng:8080/", transport=httpx.MockTransport(_h)), seen


def test_calls_only_the_search_endpoint_and_reads_three_fields():
    payload = {"results": [
        {"title": "A", "url": "https://a.fr", "content": "c", "img_src": "https://evil/x",
         "iframe_src": "https://evil/y"},
        "pas un objet",
        {"title": "B", "url": "https://b.fr"},
    ], "infoboxes": [{"content": "ignoré"}]}
    client, seen = _client(lambda r: httpx.Response(200, json=payload))
    out = client.search("procédure Qualité", 5)
    assert len(seen) == 1
    req = seen[0]
    assert req.method == "GET" and req.url.host == "searxng" and req.url.path == "/search"
    assert req.url.params["q"] == "procédure Qualité"
    assert req.url.params["format"] == "json" and req.url.params["language"] == "fr"
    assert [(r.title, r.url, r.snippet) for r in out] == [
        ("A", "https://a.fr", "c"), ("B", "https://b.fr", None)]


def test_result_list_is_bounded_before_sanitizing():
    payload = {"results": [{"title": str(i), "url": f"https://{i}.fr"} for i in range(50)]}
    client, _ = _client(lambda r: httpx.Response(200, json=payload))
    assert len(client.search("q", 2)) == 6


def test_redirect_is_not_followed():
    client, seen = _client(lambda r: httpx.Response(302, headers={"Location": "http://169.254.169.254/"}))
    with pytest.raises(WebSearchUnavailableError):
        client.search("q", 5)
    assert len(seen) == 1


@pytest.mark.parametrize("response", [
    httpx.Response(500, json={}),
    httpx.Response(200, content=b"<html>pas du json</html>"),
    httpx.Response(200, json={"results": "x"}),
    httpx.Response(200, json=["x"]),
])
def test_unusable_answers_are_unavailable(response):
    client, _ = _client(lambda r: response)
    with pytest.raises(WebSearchUnavailableError):
        client.search("q", 5)


def test_transport_error_is_unavailable():
    def boom(request):
        raise httpx.ConnectTimeout("délai", request=request)

    client, _ = _client(boom)
    with pytest.raises(WebSearchUnavailableError):
        client.search("q", 5)


@pytest.mark.parametrize("url", ["", "searxng:8080", "ftp://searxng", "http://"])
def test_base_url_must_be_absolute_http(url):
    with pytest.raises(ValueError):
        SearxngWebSearch(url)


def test_unconfigured_search_is_unavailable():
    with pytest.raises(WebSearchUnavailableError):
        UnconfiguredWebSearch().search("q", 5)
