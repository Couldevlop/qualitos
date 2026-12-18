"""Assainissement des résultats d'un moteur de recherche (ADR 0167).

Un résultat web est une donnée NON FIABLE : il finira, délimité, dans un prompt.
On n'en garde que le titre, l'adresse et l'extrait, débarrassés de tout balisage
et de tout caractère de contrôle, bornés en longueur. Une adresse qui n'est pas
http(s) est écartée avec son résultat : un lien ``javascript:`` ou ``data:``
affiché à l'utilisateur comme « source » serait un piège.
"""
from __future__ import annotations

import html
import re
import unicodedata
from urllib.parse import urlsplit

from domain.model.websearch import RawWebResult, WebResult

MAX_TITLE = 200
MAX_SNIPPET = 500
MAX_URL = 2048

_BLOCKS = re.compile(r"<(script|style)\b[^>]*>.*?</\1\s*>", re.IGNORECASE | re.DOTALL)
_TAGS = re.compile(r"<[^>]*>")
_SPACES = re.compile(r"\s+")


def clean_text(value: object, limit: int) -> str:
    """Texte brut, sans balise ni caractère de contrôle, borné à ``limit``."""
    if not isinstance(value, str):
        return ""
    text = _TAGS.sub(" ", _BLOCKS.sub(" ", value))
    # Le dés-échappement peut révéler des balises encodées (&lt;script&gt;) :
    # on repasse après lui, pour qu'aucune ne survive sous forme de texte.
    text = html.unescape(text)
    text = _TAGS.sub(" ", _BLOCKS.sub(" ", text))
    text = "".join(
        " " if unicodedata.category(c) in {"Cc", "Cf", "Zl", "Zp"} else c for c in text
    )
    text = _SPACES.sub(" ", text).strip()
    if len(text) > limit:
        text = text[: limit - 1].rstrip() + "…"
    return text


def clean_url(value: object) -> str | None:
    """Adresse http(s) absolue, ou ``None`` si elle doit être écartée."""
    if not isinstance(value, str):
        return None
    url = value.strip()
    if not url or len(url) > MAX_URL:
        return None
    if any(c.isspace() or unicodedata.category(c) in {"Cc", "Cf"} for c in url):
        return None
    try:
        parts = urlsplit(url)
        host = parts.hostname
    except ValueError:
        return None
    if parts.scheme.lower() not in {"http", "https"} or not host:
        return None
    return url


def sanitize(results: list[RawWebResult], max_results: int) -> list[WebResult]:
    """Assainit, dédoublonne par adresse et borne le nombre de résultats."""
    out: list[WebResult] = []
    seen: set[str] = set()
    for raw in results:
        if len(out) >= max_results:
            break
        url = clean_url(raw.url)
        if url is None or url in seen:
            continue
        title = clean_text(raw.title, MAX_TITLE)
        if not title:
            continue
        seen.add(url)
        out.append(WebResult(title=title, url=url, snippet=clean_text(raw.snippet, MAX_SNIPPET)))
    return out
