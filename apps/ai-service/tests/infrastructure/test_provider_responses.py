"""Provider adapters — exercise success + error paths with mocked httpx."""
from __future__ import annotations

import json

import httpx
import pytest

from domain.model.completion import CompletionRequest, ProviderName
from domain.model.errors import ProviderUnavailableError
from infrastructure.providers import (
    AnthropicProvider,
    MistralProvider,
    OllamaProvider,
)


def _client(handler: httpx.MockTransport) -> httpx.Client:
    return httpx.Client(transport=handler, timeout=5.0)


def test_ollama_success():
    def handler(req: httpx.Request) -> httpx.Response:
        return httpx.Response(
            200, json={"response": "ok answer", "eval_count": 42}
        )

    p = OllamaProvider(client=_client(httpx.MockTransport(handler)))
    out = p.complete(
        CompletionRequest(
            system_prompt="s",
            user_prompt="u",
            provider=ProviderName.OLLAMA,
        )
    )
    assert out.text == "ok answer"
    assert out.tokens_used == 42


def test_ollama_unavailable_raises():
    def handler(req: httpx.Request) -> httpx.Response:
        return httpx.Response(503, text="down")

    p = OllamaProvider(client=_client(httpx.MockTransport(handler)))
    with pytest.raises(ProviderUnavailableError):
        p.complete(
            CompletionRequest(
                system_prompt="s",
                user_prompt="u",
                provider=ProviderName.OLLAMA,
            )
        )


def test_anthropic_requires_api_key():
    p = AnthropicProvider(api_key="", client=_client(httpx.MockTransport(lambda r: httpx.Response(200))))
    with pytest.raises(ProviderUnavailableError):
        p.complete(
            CompletionRequest(
                system_prompt="s", user_prompt="u", provider=ProviderName.ANTHROPIC
            )
        )


def test_anthropic_success_parses_content():
    def handler(req: httpx.Request) -> httpx.Response:
        body = json.loads(req.content.decode())
        assert "system" in body
        return httpx.Response(
            200,
            json={
                "content": [{"type": "text", "text": "yes"}],
                "usage": {"input_tokens": 5, "output_tokens": 3},
            },
        )

    p = AnthropicProvider(
        api_key="sk-test", client=_client(httpx.MockTransport(handler))
    )
    out = p.complete(
        CompletionRequest(
            system_prompt="s", user_prompt="u", provider=ProviderName.ANTHROPIC
        )
    )
    assert out.text == "yes"
    assert out.tokens_used == 8


def test_mistral_success():
    def handler(req: httpx.Request) -> httpx.Response:
        return httpx.Response(
            200,
            json={
                "choices": [{"message": {"content": "hi"}}],
                "usage": {"total_tokens": 11},
            },
        )

    p = MistralProvider(api_key="sk-test", client=_client(httpx.MockTransport(handler)))
    out = p.complete(
        CompletionRequest(
            system_prompt="s", user_prompt="u", provider=ProviderName.MISTRAL
        )
    )
    assert out.text == "hi"


def test_anthropic_rejects_attacker_url():
    with pytest.raises(PermissionError):
        AnthropicProvider(base_url="https://evil.example.com/x")


def test_mistral_rejects_attacker_url():
    with pytest.raises(PermissionError):
        MistralProvider(base_url="https://attacker.local/x")


def test_ollama_rejects_attacker_url():
    with pytest.raises(PermissionError):
        OllamaProvider(base_url="http://attacker.com:1234")


def test_remote_providers_are_configured_only_with_their_key(monkeypatch):
    monkeypatch.delenv("ANTHROPIC_API_KEY", raising=False)
    monkeypatch.delenv("MISTRAL_API_KEY", raising=False)
    assert AnthropicProvider(api_key="").is_configured() is False
    assert MistralProvider(api_key="").is_configured() is False
    assert AnthropicProvider(api_key="k").is_configured() is True
    assert MistralProvider(api_key="k").is_configured() is True


def test_remote_provider_key_can_come_from_the_environment(monkeypatch):
    monkeypatch.setenv("MISTRAL_API_KEY", "from-env")
    assert MistralProvider().is_configured() is True


def test_local_provider_needs_no_key():
    assert OllamaProvider(base_url="http://ollama:11434", model="m").is_configured() is True


def _capturing(sent: list, reply: dict) -> httpx.Client:
    def handler(req: httpx.Request) -> httpx.Response:
        sent.append(json.loads(req.content.decode()))
        return httpx.Response(200, json=reply)

    return _client(httpx.MockTransport(handler))


_SCHEMA = {"type": "object", "properties": {"titre": {"type": "string"}}, "required": ["titre"]}


def test_ollama_forwards_the_response_format_and_the_context_window():
    sent: list = []
    p = OllamaProvider(client=_capturing(sent, {"response": "{}", "eval_count": 1}))
    for fmt in (_SCHEMA, "json"):
        p.complete(
            CompletionRequest(
                system_prompt="s", user_prompt="u", provider=ProviderName.OLLAMA, response_format=fmt
            )
        )
    assert sent[0]["format"] == _SCHEMA
    assert sent[1]["format"] == "json"
    assert sent[0]["options"]["num_ctx"] == OllamaProvider.DEFAULT_NUM_CTX == 8192


def test_ollama_sends_no_format_unless_asked_and_lets_ollama_pick_its_context():
    sent: list = []
    p = OllamaProvider(client=_capturing(sent, {"response": "ok"}), num_ctx=None)
    p.complete(CompletionRequest(system_prompt="s", user_prompt="u", provider=ProviderName.OLLAMA))
    assert "format" not in sent[0]
    assert "num_ctx" not in sent[0]["options"]
    assert sent[0]["options"]["num_predict"] == 1024


def test_ollama_refuses_a_non_positive_context_window():
    with pytest.raises(ValueError):
        OllamaProvider(num_ctx=0)


def test_remote_providers_ignore_the_response_format():
    request = CompletionRequest(
        system_prompt="s", user_prompt="u", provider=ProviderName.MISTRAL, response_format=_SCHEMA
    )
    sent: list = []
    MistralProvider(
        api_key="k", client=_capturing(sent, {"choices": [{"message": {"content": "x"}}]})
    ).complete(request)
    AnthropicProvider(
        api_key="k", client=_capturing(sent, {"content": [{"type": "text", "text": "x"}]})
    ).complete(request)
    assert set(sent[0]) == {"model", "messages", "max_tokens", "temperature"}
    assert set(sent[1]) == {"model", "system", "messages", "max_tokens", "temperature"}
