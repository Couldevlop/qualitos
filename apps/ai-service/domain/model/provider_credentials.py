"""Clés d'API d'un fournisseur, transmises par le moteur pour UNE requête (ADR 0169).

Le moteur résout la clé effective d'un client — la sienne, sinon celle de la
plateforme saisie dans la console — et la joint à l'appel, sur le seul canal du
jeton de service. Cet objet la porte jusqu'à l'adaptateur du fournisseur, et nulle
part ailleurs : il ne s'imprime pas, ne se journalise pas, ne se sérialise pas.

Chaque clé est liée à SON fournisseur. Une clé Mistral ne peut pas partir vers
Anthropic : l'adaptateur ne lit que la clé de son propre nom.
"""
from __future__ import annotations

import re
from dataclasses import dataclass, field
from types import MappingProxyType
from typing import Mapping

from domain.model.completion import ProviderName

# Caractères visibles de l'ASCII, sans espace : une clé d'API n'en contient pas
# d'autre, et un retour à la ligne glissé ici irait s'écrire dans l'en-tête HTTP
# envoyé au fournisseur (injection d'en-tête).
_KEY_PATTERN = re.compile(r"[\x21-\x7e]{16,512}")

# Seuls les fournisseurs externes ont une clé : le modèle local n'en a pas.
KEYED_PROVIDERS: frozenset[ProviderName] = frozenset(
    {ProviderName.MISTRAL, ProviderName.ANTHROPIC}
)


@dataclass(frozen=True, slots=True)
class ProviderCredentials:
    """Les clés d'une requête, par fournisseur. Vide : l'environnement s'applique."""

    _keys: Mapping[ProviderName, str] = field(
        default_factory=lambda: MappingProxyType({}), repr=False
    )

    @staticmethod
    def empty() -> "ProviderCredentials":
        return ProviderCredentials()

    @staticmethod
    def of(keys: Mapping[ProviderName, str]) -> "ProviderCredentials":
        """Valide chaque clé ; refuse sans jamais citer la valeur refusée."""
        checked: dict[ProviderName, str] = {}
        for provider, key in keys.items():
            if provider not in KEYED_PROVIDERS:
                raise ValueError(f"provider takes no API key: {provider.value}")
            if not isinstance(key, str) or not _KEY_PATTERN.fullmatch(key):
                raise ValueError(f"malformed API key for provider {provider.value}")
            checked[provider] = key
        return ProviderCredentials(MappingProxyType(checked))

    def key_for(self, provider: ProviderName) -> str | None:
        return self._keys.get(provider)

    def providers(self) -> frozenset[ProviderName]:
        return frozenset(self._keys)

    def __bool__(self) -> bool:
        return bool(self._keys)

    def __repr__(self) -> str:
        names = ",".join(sorted(p.value for p in self._keys))
        return f"ProviderCredentials(<redacted: {names}>)"

    __str__ = __repr__
