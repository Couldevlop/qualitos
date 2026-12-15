"""Tenant + user context value objects.

A request is always bound to a tenant (from JWT) — never trust body input.
"""
from __future__ import annotations

from dataclasses import dataclass
from uuid import UUID


@dataclass(frozen=True, slots=True)
class TenantContext:
    """Tenant identification, propagated from JWT validation."""

    tenant_id: UUID
    issuer: str

    def __post_init__(self) -> None:
        if not isinstance(self.tenant_id, UUID):
            raise ValueError("tenant_id must be a UUID")
        if not self.issuer:
            raise ValueError("issuer required")


@dataclass(frozen=True, slots=True)
class UserContext:
    """Authenticated user calling the AI service."""

    user_id: UUID
    tenant: TenantContext
    roles: frozenset[str]
    correlation_id: str
    # True only for a `client_credentials` token of a service client declared
    # trusted (TRUSTED_SERVICE_AZP), whose tenant came from X-Tenant-Id
    # (ADR 0048). A person's token, whatever its roles, is never one.
    service_client: bool = False

    def has_role(self, role: str) -> bool:
        return role in self.roles
