"""Use cases."""
from .complete_text import CompleteTextUseCase, CompleteTextRequest, CompleteTextResult
from .rag_ingest import (
    IngestResult,
    RagIngestUseCase,
    SourceDocument,
    UnlicensedSourceError,
)
from .rag_query import RagQueryUseCase, RagQueryRequest, RagQueryResult
from .procedure_web_search import ProcedureWebSearchResult, ProcedureWebSearchUseCase
from .nlq_ask import NlqAskUseCase, NlqAskRequest
from .federated_train_round import FederatedTrainRoundUseCase
from .predict import KpiForecastUseCase, NcClusterUseCase, SupplierRiskUseCase
from .spc_detect import SpcDetectUseCase, SpcForecastUseCase
from .anomaly_detect import AnomalyDetectUseCase, AnomalyExplainUseCase
from .complaint_analyze import ComplaintAnalyzeUseCase
from .transcribe import TranscribeUseCase
from .generate_norm_doc import (
    GenerateNormDocUseCase,
    GenerateNormDocRequest,
    GenerateNormDocResult,
)
from .mock_audit import (
    MockAuditUseCase,
    MockAuditUseCaseRequest,
    MockAuditUseCaseResult,
)

__all__ = [
    "ProcedureWebSearchResult",
    "ProcedureWebSearchUseCase",
    "MockAuditUseCase",
    "MockAuditUseCaseRequest",
    "MockAuditUseCaseResult",
    "AnomalyDetectUseCase",
    "AnomalyExplainUseCase",
    "ComplaintAnalyzeUseCase",
    "TranscribeUseCase",
    "GenerateNormDocUseCase",
    "GenerateNormDocRequest",
    "GenerateNormDocResult",
    "KpiForecastUseCase",
    "NcClusterUseCase",
    "SupplierRiskUseCase",
    "CompleteTextUseCase",
    "CompleteTextRequest",
    "CompleteTextResult",
    "IngestResult",
    "RagIngestUseCase",
    "SourceDocument",
    "UnlicensedSourceError",
    "RagQueryUseCase",
    "RagQueryRequest",
    "RagQueryResult",
    "NlqAskUseCase",
    "NlqAskRequest",
    "FederatedTrainRoundUseCase",
    "SpcDetectUseCase",
    "SpcForecastUseCase",
    "AnomalyDetectUseCase",
]
