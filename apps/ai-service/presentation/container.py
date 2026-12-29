"""Dependency-injection container.

Pure Python DI â€” no framework. Builds use cases from infra adapters.
Tests substitute fakes/stubs.
"""
from __future__ import annotations

import os
from dataclasses import dataclass
from typing import Any

from application.usecase import (
    AnomalyDetectUseCase,
    AnomalyExplainUseCase,
    ComplaintAnalyzeUseCase,
    CompleteTextUseCase,
    FederatedTrainRoundUseCase,
    GenerateNormDocUseCase,
    KpiForecastUseCase,
    MockAuditUseCase,
    NcClusterUseCase,
    NlqAskUseCase,
    RagIngestUseCase,
    ProcedureWebSearchUseCase,
    RagQueryUseCase,
    SpcDetectUseCase,
    SpcForecastUseCase,
    SupplierRiskUseCase,
    TranscribeUseCase,
)
from application.usecase.rank_requirements import RankRequirementsUseCase
from application.usecase.screen_prompts import ScreenPromptsUseCase
from domain.model.completion import ProviderName
from domain.model.provider_credentials import ProviderCredentials
from domain.port.ai_provider import AIProvider
from domain.port.embedder import Embedder
from domain.port.federated_client import FederatedClient
from domain.port.pii_filter import PiiFilter
from domain.port.prompt_audit_logger import PromptAuditLogger
from domain.port.prompt_injection_filter import PromptInjectionFilter
from domain.port.sql_executor import ReadOnlySqlExecutor
from domain.port.sql_validator import SqlValidator
from domain.port.vector_store import VectorStore
from domain.port.web_search import WebSearchPort
from federated.opt_in_federated_client import OptInFederatedClient
from infrastructure.guardrails import (
    HeuristicInjectionFilter,
    PresidioPiiFilter,
)
from infrastructure.nlq import (
    InMemoryReadOnlyExecutor,
    JdbcReadOnlyExecutor,
    SqlglotValidator,
)
from infrastructure.persistence import JsonPromptAuditLogger
from infrastructure.providers import (
    AnthropicProvider,
    MistralProvider,
    OllamaProvider,
)
from infrastructure.vector import (
    BgeM3Embedder,
    InMemoryVectorStore,
    QdrantVectorStore,
)
from infrastructure.vector.bge_m3_embedder import DeterministicEmbedder
from infrastructure.vector.caching_embedder import CachingEmbedder
from infrastructure.vector.ollama_embedder import OllamaEmbedder
from infrastructure.websearch import SearxngWebSearch, UnconfiguredWebSearch


def _ollama_num_ctx() -> int | None:
    """Fenêtre de contexte Ollama (``OLLAMA_NUM_CTX``) : vide, la valeur de l'adaptateur.

    ``0`` laisse Ollama choisir (son défaut, 4 096 jetons en 0.32.3) ; un autre entier
    est transmis tel quel dans ``options.num_ctx``.
    """
    raw = (os.environ.get("OLLAMA_NUM_CTX") or "").strip()
    if not raw:
        return OllamaProvider.DEFAULT_NUM_CTX
    value = int(raw)
    return None if value == 0 else value


def _ollama_num_predict_max() -> int | None:
    """Plafond de jetons générés par Ollama (``OLLAMA_NUM_PREDICT_MAX``) : vide, aucun.

    Un entier positif borne ``options.num_predict`` de chaque appel ; ``0`` ou une
    variable absente laissent passer la demande de l'appelant.
    """
    raw = (os.environ.get("OLLAMA_NUM_PREDICT_MAX") or "").strip()
    if not raw:
        return None
    value = int(raw)
    return None if value == 0 else value


def build_embedder() -> Embedder:
    """Choisit l'adaptateur d'embeddings du RAG (ADR 0049).

    Trois voies, TOUJOURS explicites :

    * ``ollama`` — le calcul est délégué au serveur Ollama déjà déployé, qui sert
      BGE-M3 sans que l'image embarque torch ;
    * ``local`` — le modèle est chargé dans le processus (nécessite l'extra
      ``ml``), pour un déploiement sans serveur d'inférence séparé ;
    * ``deterministic`` — vecteurs de hachage, pour le développement et les tests
      uniquement : ils ne portent AUCUN sens sémantique.

    Le point important est ce qui n'existe plus : le repli silencieux. L'image de
    production n'ayant pas ``FlagEmbedding``, l'adaptateur BGE-M3 rendait
    jusqu'ici un embedder de hachage sans le dire, et le RAG répondait avec des
    voisinages arbitraires — une réponse fausse et sûre d'elle, sur le module
    dont toute la valeur tient à citer ses sources.
    """
    choice = (os.environ.get("EMBEDDINGS_PROVIDER") or "").strip().lower()
    if not choice:
        # Un serveur d'inférence configuré signale un environnement déployé.
        choice = "ollama" if os.environ.get("OLLAMA_BASE_URL") else ""
    if not choice:
        raise RuntimeError(
            "Embeddings non configurées : renseigner EMBEDDINGS_PROVIDER "
            "(ollama | local | deterministic) ou OLLAMA_BASE_URL."
        )
    if choice == "ollama":
        return OllamaEmbedder()
    if choice == "local":
        embedder = BgeM3Embedder()
        if not embedder.is_loaded():
            raise RuntimeError(
                "EMBEDDINGS_PROVIDER=local mais le modèle BGE-M3 n'a pas pu être "
                "chargé : installer l'extra « ml », ou basculer sur ollama."
            )
        return embedder
    if choice == "deterministic":
        # Même dimension qu'en production : une dimension différente rendrait la
        # collection vectorielle incompatible d'un environnement à l'autre.
        return DeterministicEmbedder(BgeM3Embedder.DIMENSION)
    raise ValueError(
        f"EMBEDDINGS_PROVIDER inconnu : « {choice} » "
        "(attendu : ollama | local | deterministic)"
    )


@dataclass(slots=True)
class Container:
    providers: dict[ProviderName, AIProvider]
    pii_filter: PiiFilter
    injection_filter: PromptInjectionFilter
    audit_logger: PromptAuditLogger
    vector_store: VectorStore
    embedder: Embedder
    requirement_embedder: Embedder
    sql_validator: SqlValidator
    sql_executor: ReadOnlySqlExecutor
    federated_client: FederatedClient
    web_search: WebSearchPort

    @classmethod
    def build_default(cls, overrides: dict[str, Any] | None = None) -> "Container":
        o = overrides or {}
        providers: dict[ProviderName, AIProvider] = o.get("providers") or {
            # Modèle/endpoint Ollama configurables par env (cf. ADR 0014) — permet un
            # petit modèle en dev (llama3.2:1b) tenant dans le timeout CPU.
            ProviderName.OLLAMA: OllamaProvider(
                base_url=os.environ.get("OLLAMA_BASE_URL", "http://ollama:11434"),
                model=os.environ.get("OLLAMA_MODEL", "llama3.1:8b"),
                # Timeout large : l'inférence CPU + chargement à froid du modèle dépasse 30 s.
                timeout_s=float(os.environ.get("OLLAMA_TIMEOUT_S", "120")),
                num_ctx=_ollama_num_ctx(),
                num_predict_max=_ollama_num_predict_max(),
            ),
            # Modèle Anthropic configurable par env (symétrie avec Ollama/Mistral) ;
            # la clé ANTHROPIC_API_KEY est lue par le provider lui-même (§18.2 #3).
            ProviderName.ANTHROPIC: AnthropicProvider(
                model=os.environ.get("ANTHROPIC_MODEL", "claude-opus-5"),
            ),
            # Modèle Mistral configurable par env (défaut mistral-large-latest) ; la clé
            # MISTRAL_API_KEY est lue par le provider lui-même (jamais committée, §18.2 #3).
            ProviderName.MISTRAL: MistralProvider(
                model=os.environ.get("MISTRAL_MODEL", "mistral-large-latest"),
            ),
        }
        pii_filter = o.get("pii_filter") or PresidioPiiFilter()
        injection_filter = o.get("injection_filter") or HeuristicInjectionFilter()
        audit_logger = o.get("audit_logger") or JsonPromptAuditLogger()

        vector_store: VectorStore = o.get("vector_store") or (
            QdrantVectorStore() if os.environ.get("QDRANT_URL") else InMemoryVectorStore()
        )
        embedder = o.get("embedder") or build_embedder()
        sql_validator: SqlValidator = o.get("sql_validator") or SqlglotValidator()
        sql_executor: ReadOnlySqlExecutor = o.get("sql_executor") or (
            JdbcReadOnlyExecutor()
            if os.environ.get("NLQ_READONLY_DSN")
            else InMemoryReadOnlyExecutor()
        )
        federated_client = o.get("federated_client") or OptInFederatedClient()
        # Recherche web à sens unique (ADR 0167) : SearXNG auto-hébergé, et rien
        # d'autre. Sans adresse configurée, la recherche est indisponible (503) ;
        # elle ne se rabat sur aucun moteur public.
        searxng_url = os.environ.get("SEARXNG_URL", "").strip()
        web_search: WebSearchPort = o.get("web_search") or (
            SearxngWebSearch(
                searxng_url, timeout_s=float(os.environ.get("SEARXNG_TIMEOUT_S", "8"))
            )
            if searxng_url
            else UnconfiguredWebSearch()
        )

        return cls(
            providers=providers,
            pii_filter=pii_filter,
            injection_filter=injection_filter,
            audit_logger=audit_logger,
            vector_store=vector_store,
            embedder=embedder,
            requirement_embedder=CachingEmbedder(embedder),
            sql_validator=sql_validator,
            sql_executor=sql_executor,
            federated_client=federated_client,
            web_search=web_search,
        )

    def screen_prompts(self) -> ScreenPromptsUseCase:
        # Same injection filter instance as the completion: what passes here
        # does not trip /complete for the same reason.
        return ScreenPromptsUseCase(self.injection_filter)

    def providers_for(
        self, credentials: ProviderCredentials | None = None
    ) -> dict[ProviderName, AIProvider]:
        """The providers of ONE request, with the keys the engine passed for it.

        Without credentials, the shared adapters answer with their environment
        key. With credentials, each keyed provider is swapped for a copy that
        answers with the console key (ADR 0169) — the shared adapter is never
        mutated, so a key cannot outlive its request or reach another tenant.
        """
        if not credentials:
            return self.providers
        scoped = dict(self.providers)
        for name in credentials.providers():
            base = self.providers.get(name)
            key = credentials.key_for(name)
            if base is not None and key:
                scoped[name] = base.with_api_key(key)
        return scoped

    def complete_text(self, credentials: ProviderCredentials | None = None) -> CompleteTextUseCase:
        return CompleteTextUseCase(
            self.providers_for(credentials), self.pii_filter, self.injection_filter,
            self.audit_logger,
        )

    def generate_norm_doc(
        self, credentials: ProviderCredentials | None = None
    ) -> GenerateNormDocUseCase:
        # Génération de document normatif multi-sections (Standards Hub §8.8).
        return GenerateNormDocUseCase(
            self.providers_for(credentials), self.pii_filter, self.injection_filter,
            self.audit_logger,
        )

    def mock_audit(self, credentials: ProviderCredentials | None = None) -> MockAuditUseCase:
        # Audit blanc IA (Standards Hub §8.4 onglet 7) : questions ciblées +
        # gap analysis, mêmes garde-fous LLM que la génération de documents.
        return MockAuditUseCase(
            self.providers_for(credentials), self.pii_filter, self.injection_filter,
            self.audit_logger,
        )

    def rank_requirements(self) -> RankRequirementsUseCase:
        return RankRequirementsUseCase(
            self.embedder, self.requirement_embedder, self.pii_filter
        )

    def rag_ingest(self) -> RagIngestUseCase:
        # Alimentation du corpus (ADR 0046) : documents réels du tenant, chaque
        # fragment portant son origine et sa licence.
        return RagIngestUseCase(self.vector_store, self.embedder, self.pii_filter)

    def rag_query(self, credentials: ProviderCredentials | None = None) -> RagQueryUseCase:
        return RagQueryUseCase(
            self.vector_store,
            self.embedder,
            self.providers_for(credentials),
            self.pii_filter,
            self.injection_filter,
            self.audit_logger,
        )

    def nlq_ask(self, credentials: ProviderCredentials | None = None) -> NlqAskUseCase:
        return NlqAskUseCase(
            self.providers_for(credentials),
            self.sql_validator,
            self.sql_executor,
            self.pii_filter,
            self.injection_filter,
            self.audit_logger,
        )

    def federated_round(self) -> FederatedTrainRoundUseCase:
        return FederatedTrainRoundUseCase(self.federated_client)

    def spc_detect(self) -> SpcDetectUseCase:
        # Pure compute (no external adapters): the use case wraps the domain service.
        return SpcDetectUseCase()

    def spc_forecast(self) -> SpcForecastUseCase:
        # Calcul pur (Holt + lois normales sur les limites) : aucun adaptateur.
        return SpcForecastUseCase()

    def anomaly_explain(self) -> AnomalyExplainUseCase:
        # Calcul pur (Kernel SHAP sur la forêt d'isolation) : aucun adaptateur externe.
        return AnomalyExplainUseCase()

    def complaint_analyze(self) -> ComplaintAnalyzeUseCase:
        # Calcul pur (sentiment lexical + classification) : aucun adaptateur externe.
        return ComplaintAnalyzeUseCase()

    def anomaly_detect(self) -> AnomalyDetectUseCase:
        # Calcul pur NumPy (Isolation Forest / reconstruction ACP), aucun adaptateur.
        return AnomalyDetectUseCase()

    # ---- prédictif (§6.5) : calcul pur, aucun adaptateur externe ------------------

    def kpi_forecast(self) -> KpiForecastUseCase:
        return KpiForecastUseCase()

    def supplier_risk(self) -> SupplierRiskUseCase:
        return SupplierRiskUseCase()

    def nc_cluster(self) -> NcClusterUseCase:
        return NcClusterUseCase()

    def procedure_web_search(self) -> ProcedureWebSearchUseCase:
        # Recherche web d'appui à la rédaction d'une procédure (ADR 0167).
        return ProcedureWebSearchUseCase(self.web_search)

    def transcribe(self) -> TranscribeUseCase:
        # Backend Whisper opt-in (import paresseux ; extra ml). 501 si indisponible.
        return TranscribeUseCase()
