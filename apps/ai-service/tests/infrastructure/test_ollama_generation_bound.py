"""Ollama : plafond de jetons générés et journal de chaque complétion."""
from __future__ import annotations

import json
import logging

import httpx
import pytest

from domain.model.completion import CompletionRequest, ProviderName
from domain.model.errors import ProviderUnavailableError
from infrastructure.providers import OllamaProvider

_REPLY = {
    "response": "réponse secrète",
    "eval_count": 1391,
    "prompt_eval_count": 670,
    "done_reason": "stop",
}


def _provider(sent: list, reply: dict | None = None, **kwargs) -> OllamaProvider:
    def handler(req: httpx.Request) -> httpx.Response:
        sent.append(json.loads(req.content.decode()))
        return httpx.Response(200, json=reply if reply is not None else _REPLY)

    client = httpx.Client(transport=httpx.MockTransport(handler), timeout=5.0)
    return OllamaProvider(client=client, model="lucie", **kwargs)


def _request(max_tokens: int = 8000, user_prompt: str = "invite") -> CompletionRequest:
    return CompletionRequest(
        system_prompt="système", user_prompt=user_prompt, provider=ProviderName.OLLAMA,
        max_tokens=max_tokens,
    )


def test_the_bound_caps_a_larger_request():
    sent: list = []
    _provider(sent, num_predict_max=2300).complete(_request(8000))
    assert sent[0]["options"]["num_predict"] == 2300


def test_a_smaller_request_passes_under_the_bound():
    sent: list = []
    _provider(sent, num_predict_max=2300).complete(_request(512))
    assert sent[0]["options"]["num_predict"] == 512


def test_without_bound_the_request_passes_as_is():
    sent: list = []
    _provider(sent).complete(_request(8000))
    assert sent[0]["options"]["num_predict"] == 8000


@pytest.mark.parametrize("bad", [0, -1])
def test_a_non_positive_bound_is_refused(bad):
    with pytest.raises(ValueError):
        OllamaProvider(num_predict_max=bad)


def test_each_completion_logs_counts_reason_and_duration_without_text(caplog):
    sent: list = []
    with caplog.at_level(logging.INFO, logger="infrastructure.providers.ollama_provider"):
        _provider(sent, num_predict_max=2300).complete(_request(8000, "Jean Dupont, contexte"))
    text = caplog.text
    assert "num_predict=2300" in text
    assert "prompt_eval_count=670" in text
    assert "eval_count=1391" in text
    assert "done_reason=stop" in text
    assert "duration_ms=" in text
    assert "réponse secrète" not in text
    assert "Jean Dupont" not in text
    assert "système" not in text


def test_a_reply_without_counts_is_still_logged(caplog):
    sent: list = []
    with caplog.at_level(logging.INFO, logger="infrastructure.providers.ollama_provider"):
        _provider(sent, reply={"response": "ok"}).complete(_request(64))
    assert "eval_count=None" in caplog.text and "done_reason=None" in caplog.text


def test_a_failed_completion_logs_its_duration_and_error_kind_only(caplog):
    def handler(req: httpx.Request) -> httpx.Response:
        raise httpx.ReadTimeout("timed out", request=req)

    client = httpx.Client(transport=httpx.MockTransport(handler), timeout=5.0)
    p = OllamaProvider(client=client, model="lucie")
    with caplog.at_level(logging.INFO, logger="infrastructure.providers.ollama_provider"):
        with pytest.raises(ProviderUnavailableError):
            p.complete(_request(8000, "Jean Dupont, contexte"))
    text = caplog.text
    assert "ollama completion failed" in text
    assert "num_predict=8000" in text
    assert "duration_ms=" in text
    assert "error=ReadTimeout" in text
    assert "Jean Dupont" not in text
