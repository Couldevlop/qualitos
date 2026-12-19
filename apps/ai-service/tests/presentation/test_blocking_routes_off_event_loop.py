"""Les routes qui attendent un modèle ne doivent pas bloquer la boucle d'événements.

Un modèle sur CPU met des dizaines de secondes à répondre. Si la route qui
l'attend bloque la boucle, ``/healthz`` ne répond plus, la sonde de vivacité
échoue trois fois et Kubernetes redémarre le service en pleine génération :
l'appelant reçoit alors « ai-service injoignable ».
"""
from __future__ import annotations

import asyncio
import importlib
import inspect
import json
import os
import time

os.environ["QOS_DEV_AUTH"] = "true"

import httpx  # noqa: E402
import pytest  # noqa: E402

from application.usecase.complete_text import CompleteTextUseCase  # noqa: E402
from domain.model.completion import (  # noqa: E402
    CompletionRequest,
    CompletionResponse,
    Confidence,
    ProviderName,
)
from domain.port.ai_provider import AIProvider  # noqa: E402
from infrastructure.guardrails import (  # noqa: E402
    HeuristicInjectionFilter,
    HeuristicPiiFilter,
)
from infrastructure.persistence import JsonPromptAuditLogger  # noqa: E402
from presentation.app import create_app  # noqa: E402

_SLOW_S = 1.0

_HEADERS = {
    "X-Dev-Claims": json.dumps(
        {
            "sub": "22222222-2222-2222-2222-222222222222",
            "tid": "11111111-1111-1111-1111-111111111111",
            "roles": ["analyst"],
        }
    )
}


class _SlowProvider(AIProvider):
    """Fournisseur qui bloque comme un appel HTTP synchrone vers Ollama."""

    def name(self) -> ProviderName:
        return ProviderName.OLLAMA

    def complete(self, request: CompletionRequest) -> CompletionResponse:
        time.sleep(_SLOW_S)
        return CompletionResponse(
            text="ok",
            provider=ProviderName.OLLAMA,
            confidence=Confidence(0.7, "heuristic"),
            tokens_used=1,
            latency_ms=int(_SLOW_S * 1000),
        )


@pytest.mark.parametrize(
    ("module", "function"),
    [
        ("presentation.routers.completion_router", "complete"),
        ("presentation.routers.nlq_router", "ask"),
        ("presentation.routers.rag_router", "query"),
        ("presentation.routers.rag_router", "ingest"),
        ("presentation.routers.standards_router", "generate_document"),
        ("presentation.routers.standards_router", "mock_audit"),
    ],
)
def test_model_routes_run_in_the_thread_pool(module: str, function: str) -> None:
    handler = getattr(importlib.import_module(module), function)
    assert not inspect.iscoroutinefunction(handler), (
        f"{module}.{function} est asynchrone mais appelle du code bloquant"
    )


def test_healthz_answers_while_a_completion_is_running() -> None:
    cr = importlib.import_module("presentation.routers.completion_router")
    providers = {ProviderName.OLLAMA: _SlowProvider()}

    class _Fake:
        def complete_text(self, credentials=None) -> CompleteTextUseCase:
            return CompleteTextUseCase(
                providers,
                HeuristicPiiFilter(),
                HeuristicInjectionFilter(),
                JsonPromptAuditLogger(),
            )

    previous = cr._container
    cr._container = _Fake()  # type: ignore[attr-defined]
    try:
        app = create_app()

        async def scenario() -> tuple[float, int, int]:
            transport = httpx.ASGITransport(app=app)
            async with httpx.AsyncClient(
                transport=transport, base_url="http://test"
            ) as client:
                started = time.perf_counter()
                completion = asyncio.create_task(
                    client.post(
                        "/v1/ai/complete",
                        json={"user_prompt": "bonjour", "provider": "ollama"},
                        headers=_HEADERS,
                    )
                )
                await asyncio.sleep(0.1)
                health = await client.get("/healthz")
                health_s = time.perf_counter() - started
                done = await completion
                return health_s, health.status_code, done.status_code

        health_s, health_status, completion_status = asyncio.run(scenario())
    finally:
        cr._container = previous  # type: ignore[attr-defined]

    assert health_status == 200
    assert completion_status == 200
    # Mesuré depuis le lancement de la génération : sans le pool de threads,
    # la boucle reste bloquée jusqu'à la fin et /healthz arrive après.
    assert health_s < _SLOW_S / 2
