"""Domain-level errors. Mapped to RFC 7807 ProblemDetail at the presentation layer."""
from __future__ import annotations


class DomainError(Exception):
    """Base for all domain errors. Mapped to ProblemDetail."""

    code: str = "domain-error"
    http_status: int = 400


class PiiViolationError(DomainError):
    code = "pii-violation"
    http_status = 422


class PromptInjectionError(DomainError):
    code = "prompt-injection-detected"
    http_status = 422


class UnsafeSqlError(DomainError):
    code = "unsafe-sql"
    http_status = 422


class ProviderUnavailableError(DomainError):
    code = "provider-unavailable"
    http_status = 503


class ImageNotSupportedError(DomainError):
    """The chosen provider does not read images: the picture is refused, never dropped."""

    code = "image-not-supported"
    http_status = 415


class CrossTenantAccessError(DomainError):
    code = "cross-tenant-access"
    http_status = 403


class RateLimitExceededError(DomainError):
    code = "rate-limit-exceeded"
    http_status = 429


class VectorStoreUnavailableError(DomainError):
    """The vector store could not perform or confirm an operation."""

    code = "vector-store-unavailable"
    http_status = 503
