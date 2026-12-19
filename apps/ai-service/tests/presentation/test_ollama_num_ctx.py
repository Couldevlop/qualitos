"""Fenêtre de contexte Ollama lue dans l'environnement (OLLAMA_NUM_CTX)."""
from __future__ import annotations

import pytest

from infrastructure.providers import OllamaProvider
from presentation.container import _ollama_num_ctx


def test_unset_takes_the_adapter_default(monkeypatch):
    monkeypatch.delenv("OLLAMA_NUM_CTX", raising=False)
    assert _ollama_num_ctx() == OllamaProvider.DEFAULT_NUM_CTX
    monkeypatch.setenv("OLLAMA_NUM_CTX", "  ")
    assert _ollama_num_ctx() == OllamaProvider.DEFAULT_NUM_CTX


def test_zero_lets_ollama_choose_and_a_value_is_passed_through(monkeypatch):
    monkeypatch.setenv("OLLAMA_NUM_CTX", "0")
    assert _ollama_num_ctx() is None
    monkeypatch.setenv("OLLAMA_NUM_CTX", "16384")
    assert _ollama_num_ctx() == 16384


def test_a_non_integer_fails_at_start_up(monkeypatch):
    monkeypatch.setenv("OLLAMA_NUM_CTX", "huit mille")
    with pytest.raises(ValueError):
        _ollama_num_ctx()
