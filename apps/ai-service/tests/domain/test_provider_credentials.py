"""ProviderCredentials: per-request keys that never print themselves (ADR 0169)."""
from __future__ import annotations

import pytest

from domain.model.completion import ProviderName
from domain.model.provider_credentials import ProviderCredentials

KEY = "k" * 20 + "WXYZ"


def test_empty_credentials_are_falsy_and_hold_no_key():
    creds = ProviderCredentials.empty()
    assert not creds
    assert creds.key_for(ProviderName.MISTRAL) is None
    assert creds.providers() == frozenset()


def test_each_key_stays_bound_to_its_provider():
    creds = ProviderCredentials.of({ProviderName.MISTRAL: KEY})
    assert creds
    assert creds.key_for(ProviderName.MISTRAL) == KEY
    assert creds.key_for(ProviderName.ANTHROPIC) is None
    assert creds.providers() == frozenset({ProviderName.MISTRAL})


def test_repr_and_str_never_show_the_key():
    creds = ProviderCredentials.of({ProviderName.MISTRAL: KEY, ProviderName.ANTHROPIC: KEY + "A"})
    for text in (repr(creds), str(creds), f"{creds}"):
        assert KEY not in text
        assert "redacted" in text
        assert "anthropic" in text and "mistral" in text


def test_the_local_model_takes_no_key():
    with pytest.raises(ValueError, match="takes no API key"):
        ProviderCredentials.of({ProviderName.OLLAMA: KEY})


@pytest.mark.parametrize(
    "bad",
    [
        "short",                       # below 16 characters
        "x" * 513,                     # above 512
        "mk-0123456789abcdef\r\nX-Evil: 1",  # header injection
        "mk-0123456789 abcdef",        # whitespace
        "mk-0123456789abcdefé",        # non-ASCII
        "",
    ],
)
def test_malformed_keys_are_refused_without_quoting_them(bad):
    with pytest.raises(ValueError) as err:
        ProviderCredentials.of({ProviderName.MISTRAL: bad})
    if bad:
        assert bad not in str(err.value)
    assert "mistral" in str(err.value)


def test_a_non_string_key_is_refused():
    with pytest.raises(ValueError):
        ProviderCredentials.of({ProviderName.MISTRAL: 1234})  # type: ignore[dict-item]


def test_credentials_cannot_be_mutated_after_validation():
    source = {ProviderName.MISTRAL: KEY}
    creds = ProviderCredentials.of(source)
    source[ProviderName.MISTRAL] = "mk-changed-after-the-fact-0000"
    assert creds.key_for(ProviderName.MISTRAL) == KEY
