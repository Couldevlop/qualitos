"""FastAPI security dependencies â€” JWT + correlation id + role guard."""
from __future__ import annotations

import os
import uuid
from typing import Callable

from fastapi import Depends, Header, HTTPException, Request, status

from domain.model.completion import ProviderName
from domain.model.errors import CrossTenantAccessError
from domain.model.provider_credentials import ProviderCredentials
from domain.model.tenant import UserContext
from infrastructure.auth import DevTokenValidator, KeycloakJwksValidator

# Lazily-instantiated singletons.
_keycloak_validator: KeycloakJwksValidator | None = None
_dev_validator: DevTokenValidator | None = None


def _get_validators() -> tuple[KeycloakJwksValidator | None, DevTokenValidator | None]:
    global _keycloak_validator, _dev_validator
    if os.environ.get("QOS_DEV_AUTH", "").lower() in {"1", "true", "yes"}:
        if _dev_validator is None:
            _dev_validator = DevTokenValidator()
        return None, _dev_validator
    if _keycloak_validator is None:
        _keycloak_validator = KeycloakJwksValidator()
    return _keycloak_validator, None


async def current_user(
    request: Request,
    authorization: str | None = Header(default=None),
    x_dev_claims: str | None = Header(default=None, alias="X-Dev-Claims"),
    x_correlation_id: str | None = Header(default=None, alias="X-Correlation-Id"),
    x_tenant_id: str | None = Header(default=None, alias="X-Tenant-Id"),
) -> UserContext:
    """Resolve the user from JWT (Keycloak) or X-Dev-Claims in dev mode.

    Appels serveur-à-serveur (ADR 0048) : un jeton `client_credentials` ne porte
    aucun tenant ; l'en-tête `X-Tenant-Id` le fournit, et n'est cru que si l'`azp`
    du jeton figure dans `TRUSTED_SERVICE_AZP`. La claim de tenant, quand elle
    existe, l'emporte toujours.
    """
    corr = x_correlation_id or str(uuid.uuid4())
    kc, dev = _get_validators()
    try:
        if dev is not None:
            if not x_dev_claims:
                raise HTTPException(status_code=401, detail="missing X-Dev-Claims")
            return dev.validate(x_dev_claims, corr)
        if not authorization or not authorization.lower().startswith("bearer "):
            raise HTTPException(status_code=401, detail="missing Bearer token")
        token = authorization.split(" ", 1)[1]
        assert kc is not None
        return kc.validate(token, corr, tenant_header=x_tenant_id)
    except CrossTenantAccessError as exc:
        raise HTTPException(status_code=401, detail=str(exc)) from exc


def require_role(role: str) -> Callable[..., UserContext]:
    def _dep(user: UserContext = Depends(current_user)) -> UserContext:
        if not user.has_role(role) and not user.has_role("admin"):
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail=f"role required: {role}",
            )
        return user

    return _dep


# Une clé par fournisseur, chacune sous SON nom : la clé Mistral ne peut pas être
# lue par l'adaptateur Anthropic (ADR 0169).
PROVIDER_KEY_HEADERS: dict[ProviderName, str] = {
    ProviderName.MISTRAL: "X-Provider-Key-Mistral",
    ProviderName.ANTHROPIC: "X-Provider-Key-Anthropic",
}


async def provider_credentials(
    request: Request,
    user: UserContext = Depends(current_user),
) -> ProviderCredentials:
    """The provider keys the engine attached to this request (ADR 0169).

    Accepted from the platform's own service client only — a token whose `azp`
    is in TRUSTED_SERVICE_AZP, or its X-Dev-Claims stand-in in development. Any
    other caller sending such a header is refused outright (403): a key header
    from a person's token is never silently used, nor silently dropped. Neither
    the refusal nor the 400 on a malformed header ever quotes the value.
    """
    found = {
        provider: value
        for provider, header in PROVIDER_KEY_HEADERS.items()
        if (value := request.headers.get(header)) is not None
    }
    if not found:
        return ProviderCredentials.empty()
    if not user.service_client:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="provider keys are accepted from the platform service only",
        )
    try:
        return ProviderCredentials.of(found)
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from None
