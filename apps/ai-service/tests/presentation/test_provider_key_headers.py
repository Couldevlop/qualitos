"""Console provider keys travel on the service channel only (ADR 0169).

The engine attaches X-Provider-Key-<Provider> to an LLM call. The ai-service uses
it for that request and that provider only, and only when the caller is the
platform's own service client. A person's token carrying the header is refused.
"""
from __future__ import annotations

import importlib
import json
import os

os.environ["QOS_DEV_AUTH"] = "true"

import pytest  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402

from domain.model.completion import (  # noqa: E402
    CompletionRequest,
    CompletionResponse,
    Confidence,
    ProviderName,
)
from domain.model.provider_credentials import ProviderCredentials  # noqa: E402
from domain.port.ai_provider import AIProvider  # noqa: E402
from infrastructure.guardrails import HeuristicInjectionFilter, HeuristicPiiFilter  # noqa: E402
from infrastructure.nlq import InMemoryReadOnlyExecutor  # noqa: E402
from infrastructure.persistence import JsonPromptAuditLogger  # noqa: E402
from infrastructure.vector import DeterministicEmbedder, InMemoryVectorStore  # noqa: E402
from presentation.app import create_app  # noqa: E402
from presentation.container import Container  # noqa: E402

TENANT = "11111111-1111-1111-1111-111111111111"
USER = "22222222-2222-2222-2222-222222222222"
CONSOLE_KEY = "console-mistral-key-0123456789"


def _claims(service_client: bool) -> dict[str, str]:
    claims = {"sub": USER, "tid": TENANT, "roles": ["quality_manager"]}
    if service_client:
        claims["service_client"] = True
    return {"X-Dev-Claims": json.dumps(claims)}


class _KeyedProvider(AIProvider):
    """Records the key each completion was made with."""

    def __init__(self, name: ProviderName, key: str, calls: list[tuple[str, str]]) -> None:
        self._name = name
        self._key = key
        self._calls = calls

    def name(self) -> ProviderName:
        return self._name

    def with_api_key(self, api_key: str) -> "_KeyedProvider":
        return _KeyedProvider(self._name, api_key, self._calls)

    def complete(self, request: CompletionRequest) -> CompletionResponse:
        self._calls.append((self._name.value, self._key))
        return CompletionResponse(
            text="ok",
            provider=self._name,
            confidence=Confidence(0.8, "heuristic"),
        )


class _Local(AIProvider):
    def __init__(self, calls: list[tuple[str, str]]) -> None:
        self._calls = calls

    def name(self) -> ProviderName:
        return ProviderName.OLLAMA

    def complete(self, request: CompletionRequest) -> CompletionResponse:
        self._calls.append(("ollama", ""))
        return CompletionResponse(
            text="ok", provider=ProviderName.OLLAMA, confidence=Confidence(0.7, "heuristic")
        )


@pytest.fixture()
def calls(monkeypatch) -> list[tuple[str, str]]:
    recorded: list[tuple[str, str]] = []
    container = Container.build_default(
        {
            "providers": {
                ProviderName.MISTRAL: _KeyedProvider(ProviderName.MISTRAL, "env-mistral", recorded),
                ProviderName.ANTHROPIC: _KeyedProvider(
                    ProviderName.ANTHROPIC, "env-anthropic", recorded
                ),
                ProviderName.OLLAMA: _Local(recorded),
            },
            "pii_filter": HeuristicPiiFilter(),
            "injection_filter": HeuristicInjectionFilter(),
            "audit_logger": JsonPromptAuditLogger(),
            "vector_store": InMemoryVectorStore(),
            "embedder": DeterministicEmbedder(dim=32),
            "sql_executor": InMemoryReadOnlyExecutor({}),
        }
    )
    module = importlib.import_module("presentation.routers.completion_router")
    monkeypatch.setattr(module, "_container", container)
    return recorded


def _complete(client: TestClient, provider: str, headers: dict[str, str]):
    return client.post(
        "/v1/ai/complete",
        json={"user_prompt": "Résume la NC", "provider": provider},
        headers=headers,
    )


def test_the_service_client_key_is_used_for_its_provider(calls):
    with TestClient(create_app()) as client:
        r = _complete(client, "mistral", {**_claims(True), "X-Provider-Key-Mistral": CONSOLE_KEY})
    assert r.status_code == 200, r.text
    assert calls == [("mistral", CONSOLE_KEY)]


def test_without_a_header_the_environment_key_still_answers(calls):
    with TestClient(create_app()) as client:
        r = _complete(client, "mistral", _claims(True))
    assert r.status_code == 200, r.text
    assert calls == [("mistral", "env-mistral")]


def test_a_mistral_key_never_reaches_anthropic(calls):
    with TestClient(create_app()) as client:
        r = _complete(
            client, "anthropic", {**_claims(True), "X-Provider-Key-Mistral": CONSOLE_KEY}
        )
    assert r.status_code == 200, r.text
    assert calls == [("anthropic", "env-anthropic")]


def test_the_local_model_is_untouched_by_key_headers(calls):
    with TestClient(create_app()) as client:
        r = _complete(client, "ollama", {**_claims(True), "X-Provider-Key-Mistral": CONSOLE_KEY})
    assert r.status_code == 200, r.text
    assert calls == [("ollama", "")]


def test_a_person_token_carrying_a_key_header_is_refused_and_nothing_is_called(calls):
    with TestClient(create_app()) as client:
        r = _complete(client, "mistral", {**_claims(False), "X-Provider-Key-Mistral": CONSOLE_KEY})
    assert r.status_code == 403
    assert CONSOLE_KEY not in r.text
    assert calls == []


def test_a_malformed_key_header_is_refused_without_echoing_it(calls):
    bad = "short-key"
    with TestClient(create_app()) as client:
        r = _complete(client, "mistral", {**_claims(True), "X-Provider-Key-Mistral": bad})
    assert r.status_code == 400
    assert bad not in r.text
    assert calls == []


def test_the_shared_adapter_keeps_its_environment_key_after_a_keyed_request(calls):
    with TestClient(create_app()) as client:
        _complete(client, "mistral", {**_claims(True), "X-Provider-Key-Mistral": CONSOLE_KEY})
        _complete(client, "mistral", _claims(True))
    assert calls == [("mistral", CONSOLE_KEY), ("mistral", "env-mistral")]


# --- every LLM route hands the request's credentials to its use case ----------------


class _RecordingContainer:
    """Stands in for the container: records the credentials, then stops the request."""

    def __init__(self) -> None:
        self.received: list[ProviderCredentials | None] = []

    def _stop(self, credentials):
        self.received.append(credentials)
        raise RuntimeError("stop here")

    def complete_text(self, credentials=None):
        return self._stop(credentials)

    def nlq_ask(self, credentials=None):
        return self._stop(credentials)

    def rag_query(self, credentials=None):
        return self._stop(credentials)

    def generate_norm_doc(self, credentials=None):
        return self._stop(credentials)

    def mock_audit(self, credentials=None):
        return self._stop(credentials)


_ROUTES = [
    ("presentation.routers.completion_router", "/v1/ai/complete",
     {"user_prompt": "bonjour", "provider": "mistral"}),
    ("presentation.routers.nlq_router", "/v1/ai/nlq/ask",
     {"question": "combien de NC ouvertes ?", "provider": "mistral"}),
    ("presentation.routers.rag_router", "/v1/ai/rag/query",
     {"question": "quelle procédure ?", "provider": "mistral"}),
    ("presentation.routers.standards_router", "/v1/ai/standards/generate-document", {
        "kind": "manual", "standard_code": "iso-9001", "standard_name": "ISO 9001:2015",
        "tenant_profile": {"organization_name": "ACME", "industry": "manufacturing",
                           "size": "PME", "language": "fr", "known_processes": ["achats"]},
        "sections": [{"key": "ctx", "title": "Contexte", "clauses": ["4.1"]}],
        "provider": "mistral"}),
    ("presentation.routers.standards_router", "/v1/ai/standards/mock-audit", {
        "standard_code": "iso-9001", "standard_name": "ISO 9001:2015",
        "industry": "manufacturing",
        "clauses": [{"clause_code": "8.1", "title": "Maîtrise opérationnelle",
                     "obligation": "must", "risk": "critical",
                     "total_requirements": 4, "covered_requirements": 0}],
        "provider": "mistral"}),
]


@pytest.mark.parametrize("module_name,path,body", _ROUTES)
def test_every_llm_route_passes_the_credentials(monkeypatch, module_name, path, body):
    recorder = _RecordingContainer()
    module = importlib.import_module(module_name)
    monkeypatch.setattr(module, "_container", recorder)
    headers = {**_claims(True), "X-Provider-Key-Mistral": CONSOLE_KEY}
    with TestClient(create_app(), raise_server_exceptions=False) as client:
        client.post(path, json=body, headers=headers)
    assert recorder.received, f"{path} never built its use case"
    creds = recorder.received[0]
    assert isinstance(creds, ProviderCredentials)
    assert creds.key_for(ProviderName.MISTRAL) == CONSOLE_KEY

