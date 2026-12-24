"""Une image jointe à une complétion : transmise au modèle local, refusée ailleurs."""
from __future__ import annotations

import base64
import importlib
import json
import logging

import httpx
import pytest
from fastapi.testclient import TestClient

from application.usecase.complete_text import CompleteTextRequest, CompleteTextUseCase
from domain.model.completion import ProviderName
from infrastructure.guardrails import HeuristicInjectionFilter, HeuristicPiiFilter
from infrastructure.persistence import JsonPromptAuditLogger
from infrastructure.providers import AnthropicProvider, MistralProvider, OllamaProvider
from presentation.app import create_app
from presentation.schemas import completion as schemas

JPEG = base64.b64encode(b"\xff\xd8\xff\xe0" + b"photo-de-la-piece" * 8).decode()
PNG = base64.b64encode(b"\x89PNG\r\n\x1a\n" + b"x" * 16).decode()
HEADERS = {
    "X-Dev-Claims": json.dumps(
        {
            "sub": "22222222-2222-2222-2222-222222222222",
            "tid": "11111111-1111-1111-1111-111111111111",
            "roles": ["analyst"],
        }
    )
}


SHOW: dict[str, object] = {}


@pytest.fixture
def sent(monkeypatch: pytest.MonkeyPatch) -> list[dict[str, object]]:
    SHOW.update(status=200, body={"capabilities": ["completion", "vision"]})
    monkeypatch.setenv("QOS_DEV_AUTH", "true")
    bodies: list[dict[str, object]] = []

    def answer(request: httpx.Request) -> httpx.Response:
        if request.url.path == "/api/show":
            return httpx.Response(int(str(SHOW["status"])), json=SHOW["body"])
        bodies.append(json.loads(request.content))
        return httpx.Response(200, json={"response": '{"defauts":[]}', "eval_count": 3})

    client = httpx.Client(transport=httpx.MockTransport(answer))
    providers = {
        ProviderName.OLLAMA: OllamaProvider(client=client),
        ProviderName.MISTRAL: MistralProvider(api_key="k", client=client),
        ProviderName.ANTHROPIC: AnthropicProvider(api_key="k", client=client),
    }

    class _Container:
        def complete_text(self, credentials: object = None) -> CompleteTextUseCase:
            return CompleteTextUseCase(
                providers, HeuristicPiiFilter(), HeuristicInjectionFilter(), JsonPromptAuditLogger()
            )

    router = importlib.import_module("presentation.routers.completion_router")
    monkeypatch.setattr(router, "_container", _Container())
    return bodies


def _post(**body: object) -> httpx.Response:
    with TestClient(create_app()) as client:
        return client.post(
            "/v1/ai/complete",
            json={"user_prompt": "décris les défauts visibles", **body},
            headers=HEADERS,
        )


@pytest.mark.parametrize("image", [JPEG, PNG])
def test_l_image_part_au_modele_local(sent: list[dict[str, object]], image: str) -> None:
    assert _post(provider="ollama", image_base64=image).status_code == 200
    assert sent[0]["images"] == [image]


def test_sans_image_l_appel_ne_change_pas(sent: list[dict[str, object]]) -> None:
    assert _post(provider="ollama").status_code == 200
    assert "images" not in sent[0]


@pytest.mark.parametrize("provider", ["mistral", "anthropic"])
def test_un_fournisseur_externe_refuse_l_image_sans_etre_appele(
    sent: list[dict[str, object]], provider: str
) -> None:
    r = _post(provider=provider, image_base64=JPEG)
    assert r.status_code == 415
    assert "does not read images" in r.json()["detail"]
    assert sent == []


@pytest.mark.parametrize("body", [{"capabilities": ["completion"]}, {"capabilities": None}, {}])
def test_un_modele_local_sans_vision_refuse_l_image(
    sent: list[dict[str, object]], body: dict[str, object]
) -> None:
    SHOW["body"] = body
    assert _post(provider="ollama", image_base64=JPEG).status_code == 415
    assert sent == []


def test_ollama_muet_sur_ses_capacites_est_indisponible(sent: list[dict[str, object]]) -> None:
    SHOW["status"] = 500
    assert _post(provider="ollama", image_base64=JPEG).status_code == 503
    assert sent == []


@pytest.mark.parametrize(
    "image", ["pas du base64 !", base64.b64encode(b"%PDF-1.7").decode(), ""]
)
def test_ce_qui_n_est_pas_une_image_est_refuse(sent: list[dict[str, object]], image: str) -> None:
    assert _post(provider="ollama", image_base64=image).status_code == 422
    assert sent == []


def test_une_image_trop_lourde_est_refusee() -> None:
    with pytest.raises(ValueError, match="at most"):
        schemas.CompletionRequestSchema(
            user_prompt="u", image_base64="A" * (schemas._IMAGE_MAX_CHARS + 1)
        )


def test_l_image_n_entre_dans_aucun_journal(
    sent: list[dict[str, object]], caplog: pytest.LogCaptureFixture
) -> None:
    with caplog.at_level(logging.DEBUG):
        assert _post(provider="ollama", image_base64=JPEG).status_code == 200
    assert sent
    assert JPEG not in caplog.text
    request = CompleteTextRequest("s", "u", ProviderName.OLLAMA, image_base64=JPEG)
    assert JPEG not in repr(request)
