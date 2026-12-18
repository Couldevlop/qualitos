"""Assainissement des résultats web non fiables (ADR 0167)."""
from __future__ import annotations

from domain.model.websearch import RawWebResult
from domain.service.web_result_sanitizer import (
    MAX_SNIPPET,
    MAX_TITLE,
    clean_text,
    clean_url,
    sanitize,
)


def test_tags_scripts_and_entities_are_removed():
    raw = "<b>Titre</b><script>alert(1)</script> &lt;script&gt;x()&lt;/script&gt; fin"
    assert clean_text(raw, 200) == "Titre fin"


def test_control_characters_and_whitespace_are_collapsed():
    assert clean_text("a\u0000b\u200bc\n\n  d\u2028e", 200) == "a b c d e"


def test_non_string_gives_empty_text():
    assert clean_text(None, 10) == "" and clean_text(42, 10) == ""


def test_lengths_are_capped():
    t = clean_text("x" * 1000, MAX_TITLE)
    assert len(t) == MAX_TITLE and t.endswith("…")


def test_only_absolute_http_urls_survive():
    assert clean_url("https://exemple.fr/a?b=1") == "https://exemple.fr/a?b=1"
    assert clean_url(" http://exemple.fr ") == "http://exemple.fr"
    for bad in ["javascript:alert(1)", "data:text/html,x", "ftp://x.fr", "file:///etc/passwd",
                "//exemple.fr", "https://", "https://a b.fr", "https://a.fr/\u0007",
                "", None, 3, "https://" + "a" * 3000, "http://[::1"]:
        assert clean_url(bad) is None, bad


def test_sanitize_filters_dedupes_and_caps():
    raws = [
        RawWebResult("<i>Un</i>", "https://a.fr", "<p>extrait</p>"),
        RawWebResult("Doublon", "https://a.fr", "x"),
        RawWebResult("Piège", "javascript:alert(1)", "x"),
        RawWebResult("", "https://b.fr", "sans titre"),
        RawWebResult("Deux", "https://c.fr", None),
        RawWebResult("Trois", "https://d.fr", "y" * 900),
        RawWebResult("Quatre", "https://e.fr", "z"),
    ]
    out = sanitize(raws, 3)
    assert [r.url for r in out] == ["https://a.fr", "https://c.fr", "https://d.fr"]
    assert out[0].title == "Un" and out[0].snippet == "extrait"
    assert out[1].snippet == ""
    assert len(out[2].snippet) == MAX_SNIPPET
