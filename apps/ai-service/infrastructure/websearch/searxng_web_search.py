"""Client SearXNG auto-hébergé (ADR 0167).

Une seule requête sortante : ``GET <SEARXNG_URL>/search`` au format JSON. Les
pages des résultats ne sont JAMAIS ouvertes (pas de SSRF) et les redirections ne
sont pas suivies : une réponse 3xx est une réponse illisible, pas une invitation
à aller ailleurs.
"""
from __future__ import annotations

from urllib.parse import urlsplit

import httpx

from domain.model.websearch import RawWebResult, WebSearchUnavailableError


class SearxngWebSearch:
    def __init__(
        self,
        base_url: str,
        timeout_s: float = 8.0,
        transport: httpx.BaseTransport | None = None,
    ) -> None:
        parts = urlsplit(base_url)
        if parts.scheme not in {"http", "https"} or not parts.hostname:
            raise ValueError("SEARXNG_URL doit être une adresse http(s) absolue")
        self._endpoint = base_url.rstrip("/") + "/search"
        self._timeout = timeout_s
        self._transport = transport

    def search(self, query: str, max_results: int) -> list[RawWebResult]:
        params = {
            "q": query,
            "format": "json",
            "language": "fr",
            "categories": "general",
            "safesearch": "1",
        }
        try:
            with httpx.Client(
                timeout=self._timeout, follow_redirects=False, transport=self._transport
            ) as client:
                response = client.get(self._endpoint, params=params)
        except httpx.HTTPError as exc:
            raise WebSearchUnavailableError("moteur de recherche injoignable") from exc
        if response.status_code != 200:
            raise WebSearchUnavailableError(
                f"moteur de recherche en erreur ({response.status_code})"
            )
        try:
            payload = response.json()
        except ValueError as exc:
            raise WebSearchUnavailableError("réponse du moteur illisible") from exc
        items = payload.get("results") if isinstance(payload, dict) else None
        if not isinstance(items, list):
            raise WebSearchUnavailableError("réponse du moteur illisible")
        # Seuls trois champs sont lus ; tout le reste de la réponse est ignoré.
        # On en prend un peu plus que demandé : l'assainissement en écartera.
        return [
            RawWebResult(title=i.get("title"), url=i.get("url"), snippet=i.get("content"))
            for i in items[: max_results * 3]
            if isinstance(i, dict)
        ]


class UnconfiguredWebSearch:
    """Port retenu quand SEARXNG_URL n'est pas posé : la recherche est indisponible."""

    def search(self, query: str, max_results: int) -> list[RawWebResult]:
        raise WebSearchUnavailableError("recherche web non configurée (SEARXNG_URL)")
