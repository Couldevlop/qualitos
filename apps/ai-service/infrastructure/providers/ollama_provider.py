"""Ollama HTTP adapter (default on-prem LLM)."""
from __future__ import annotations

import logging
import time

import httpx

from domain.model.completion import (
    CompletionRequest,
    CompletionResponse,
    Confidence,
    ProviderName,
)
from domain.model.errors import ProviderUnavailableError
from ._allowlist import assert_host_allowed
from infrastructure.ai_provider_base import AIProviderBase

_DEFAULT_TIMEOUT_S = 30.0
# Fenêtre de contexte demandée à Ollama (`num_ctx`). Sans elle, Ollama 0.32.3 charge
# le modèle avec 4 096 jetons et COUPE en silence une invite plus longue (mesuré en
# préprod avec Lucie-7B : une invite de 19 967 caractères, au plafond du garde IA du
# moteur (20 000), compte 5 304 jetons ; à 4 096 Ollama n'en lit que 2 051). 8 192
# laisse à cette invite environ 2 900 jetons de sortie (procédures rédigées mesurées :
# 902 et 1 371 jetons). Coût mesuré : Lucie-7B chargée occupe 5 127 Mio à 8 192 (Ollama
# de l'hôte) ; à 4 096, /api/ps donnait 4 499 Mio en préprod. None : le défaut d'Ollama.
_DEFAULT_NUM_CTX = 8192

_log = logging.getLogger(__name__)


class OllamaProvider(AIProviderBase):
    """Calls a local Ollama server (default: llama3.1:8b)."""

    DEFAULT_NUM_CTX = _DEFAULT_NUM_CTX

    def __init__(
        self,
        base_url: str = "http://ollama:11434",
        model: str = "llama3.1:8b",
        timeout_s: float = _DEFAULT_TIMEOUT_S,
        client: httpx.Client | None = None,
        num_ctx: int | None = _DEFAULT_NUM_CTX,
        num_predict_max: int | None = None,
    ) -> None:
        assert_host_allowed(base_url)
        if num_ctx is not None and num_ctx < 1:
            raise ValueError("num_ctx must be positive")
        if num_predict_max is not None and num_predict_max < 1:
            raise ValueError("num_predict_max must be positive")
        self._num_ctx = num_ctx
        # Plafond de jetons générés, propre au déploiement (OLLAMA_NUM_PREDICT_MAX) :
        # il se règle sur le débit du serveur et sur OLLAMA_TIMEOUT_S, pour qu'Ollama
        # s'arrête de lui-même (done_reason « length ») avant que le délai ne coupe
        # la requête. None : la demande de l'appelant passe telle quelle.
        self._num_predict_max = num_predict_max
        self._base_url = base_url.rstrip("/")
        self._model = model
        self._timeout = timeout_s
        self._client = client or httpx.Client(timeout=timeout_s)

    def name(self) -> ProviderName:
        return ProviderName.OLLAMA

    def supports_images(self) -> bool:
        """Ask Ollama whether the installed model reads images.

        The model is a deployment choice, and Ollama may answer without the picture
        when its model cannot see it. An answer that lists no capability means no.
        """
        try:
            resp = self._client.post(f"{self._base_url}/api/show", json={"model": self._model})
            resp.raise_for_status()
        except httpx.HTTPError as exc:
            raise ProviderUnavailableError(f"Ollama unavailable: {exc}") from exc
        return "vision" in (resp.json().get("capabilities") or [])

    def complete(self, request: CompletionRequest) -> CompletionResponse:
        url = f"{self._base_url}/api/generate"
        num_predict = request.max_tokens
        if self._num_predict_max is not None:
            num_predict = min(num_predict, self._num_predict_max)
        options: dict[str, object] = {
            "num_predict": num_predict,
            "temperature": request.temperature,
        }
        if self._num_ctx is not None:
            options["num_ctx"] = self._num_ctx
        payload: dict[str, object] = {
            "model": self._model,
            "prompt": f"{request.system_prompt}\n\n{request.user_prompt}",
            "stream": False,
            "options": options,
        }
        if request.response_format is not None:
            # "json" ou un schéma JSON : Ollama en tire une grammaire qui contraint la
            # sortie (noms de clés exacts, bornes minItems/maxItems/enum respectées).
            payload["format"] = request.response_format
        if request.image_base64 is not None:
            payload["images"] = [request.image_base64]
        started = time.monotonic()
        try:
            resp = self._client.post(url, json=payload)
            resp.raise_for_status()
        except (httpx.HTTPError, httpx.TimeoutException) as exc:
            # Sans réponse, Ollama ne dit rien de ses jetons : seuls la durée et la
            # nature de l'échec sont connus.
            _log.warning(
                "ollama completion failed model=%s num_predict=%d duration_ms=%d error=%s",
                self._model, num_predict, int((time.monotonic() - started) * 1000),
                type(exc).__name__,
            )
            raise ProviderUnavailableError(f"Ollama unavailable: {exc}") from exc
        elapsed = int((time.monotonic() - started) * 1000)
        data = resp.json()
        # Ni l'invite ni la réponse : des comptes, la raison de l'arrêt et la durée.
        _log.info(
            "ollama completion model=%s num_predict=%d prompt_eval_count=%s eval_count=%s "
            "done_reason=%s duration_ms=%d",
            self._model, num_predict, data.get("prompt_eval_count"), data.get("eval_count"),
            data.get("done_reason"), elapsed,
        )
        return CompletionResponse(
            text=data.get("response", "").strip(),
            provider=ProviderName.OLLAMA,
            confidence=Confidence(value=0.7, method="heuristic"),
            tokens_used=data.get("eval_count", 0),
            latency_ms=elapsed,
        )
