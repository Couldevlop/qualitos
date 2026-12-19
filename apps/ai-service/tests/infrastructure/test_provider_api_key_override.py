"""with_api_key: the console key replaces the environment key, for one adapter copy."""
from __future__ import annotations

import httpx
import pytest

from domain.model.completion import CompletionRequest, ProviderName
from infrastructure.providers import AnthropicProvider, MistralProvider, OllamaProvider

_REQ = {"system_prompt": "s", "user_prompt": "u"}


def _recording_client(seen: list[httpx.Request], payload: dict) -> httpx.Client:
    def handler(req: httpx.Request) -> httpx.Response:
        seen.append(req)
        return httpx.Response(200, json=payload)

    return httpx.Client(transport=httpx.MockTransport(handler), timeout=5.0)


def test_mistral_copy_answers_with_the_console_key_and_leaves_the_shared_adapter_alone():
    seen: list[httpx.Request] = []
    client = _recording_client(seen, {"choices": [{"message": {"content": "ok"}}]})
    shared = MistralProvider(api_key="env-key-0000000000000", model="m-small", client=client)

    scoped = shared.with_api_key("console-key-1111111111")
    scoped.complete(CompletionRequest(provider=ProviderName.MISTRAL, **_REQ))
    shared.complete(CompletionRequest(provider=ProviderName.MISTRAL, **_REQ))

    assert seen[0].headers["Authorization"] == "Bearer console-key-1111111111"
    assert seen[1].headers["Authorization"] == "Bearer env-key-0000000000000"
    # Same model and endpoint: only the key changes.
    assert b'"m-small"' in seen[0].content
    assert seen[0].url == seen[1].url
    assert scoped.is_configured()


def test_mistral_copy_is_configured_even_without_an_environment_key(monkeypatch):
    monkeypatch.delenv("MISTRAL_API_KEY", raising=False)
    shared = MistralProvider()
    assert not shared.is_configured()
    assert shared.with_api_key("console-key-1111111111").is_configured()


def test_anthropic_copy_answers_with_the_console_key():
    seen: list[httpx.Request] = []
    client = _recording_client(seen, {"content": [{"type": "text", "text": "ok"}]})
    shared = AnthropicProvider(api_key="env-key-0000000000000", client=client)

    shared.with_api_key("console-key-2222222222").complete(
        CompletionRequest(provider=ProviderName.ANTHROPIC, **_REQ)
    )

    assert seen[0].headers["x-api-key"] == "console-key-2222222222"


@pytest.mark.parametrize("cls", [MistralProvider, AnthropicProvider])
def test_an_empty_override_is_refused(cls):
    with pytest.raises(ValueError):
        cls(api_key="env-key-0000000000000").with_api_key("")


def test_the_local_model_refuses_a_key_rather_than_ignoring_it():
    with pytest.raises(ValueError, match="takes no API key"):
        OllamaProvider().with_api_key("console-key-1111111111")
