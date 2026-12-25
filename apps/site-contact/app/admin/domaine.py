"""Les règles de sécurité de l'administration, sans cadre ni base.

Tout ce qui décide d'un accès est ici et se teste en Python nu : verrouillage
après échecs, acceptation d'un code à usage unique, expiration d'une session,
troncature de l'adresse journalisée.
"""

from __future__ import annotations

import enum
import hmac
import ipaddress
from dataclasses import dataclass
from datetime import datetime, timedelta
from typing import Protocol

CODE_CHIFFRES = 6
# ±1 pas de 30 s : la tolérance d'horloge que recommande la RFC 6238 (§5.2)
# pour un téléphone légèrement décalé, et pas davantage.
TOLERANCE_PAS = 1


class Role(str, enum.Enum):
    """Les deux comptes d'administration, fixes. Le rôle EST le compte."""

    ADMIN = "admin"
    REDACTION = "redaction"

    @property
    def voit_les_devis(self) -> bool:
        # Les demandes de devis portent des données de prospects : le compte de
        # rédaction n'a aucune raison de les lire.
        return self is Role.ADMIN


def tronque_adresse(adresse: str) -> str:
    """L'adresse à journaliser : le réseau, pas la machine.

    /24 en IPv4, /48 en IPv6. Assez pour reconnaître une série de tentatives
    venues du même endroit ; pas assez pour désigner une personne.
    """
    try:
        ip = ipaddress.ip_address(adresse)
    except ValueError:
        return "inconnue"
    longueur = 24 if ip.version == 4 else 48
    return str(ipaddress.ip_network(f"{ip}/{longueur}", strict=False))


@dataclass(frozen=True)
class PolitiqueVerrou:
    """Combien d'échecs avant de refuser sans même vérifier.

    Deux compteurs, aucun définitif. Par réseau d'origine, il arrête celui qui
    insiste ; pour un compte entier, il arrête celui qui change d'adresse à
    chaque essai. Un verrou définitif sur un compte serait un moyen
    gratuit d'interdire l'administration à son titulaire : les deux sont donc
    bornés dans le temps et se lèvent seuls, une fois la fenêtre passée.
    """

    max_par_adresse: int = 5
    fenetre_adresse: timedelta = timedelta(minutes=15)
    max_global: int = 20
    fenetre_globale: timedelta = timedelta(hours=1)

    def verrouille(self, echecs_adresse: int, echecs_globaux: int) -> bool:
        return echecs_adresse >= self.max_par_adresse or echecs_globaux >= self.max_global


def pas_accepte(code: str, attendus: dict[int, str], dernier_pas: int) -> int | None:
    """Le pas de temps que ce code prouve, ou None.

    `attendus` associe chaque pas de la fenêtre tolérée au code attendu. Un code
    n'est accepté que pour un pas STRICTEMENT postérieur au dernier pas déjà
    utilisé : c'est ce qui empêche de rejouer un code vu par-dessus l'épaule ou
    intercepté, même dans ses trente secondes de validité. Chaque comparaison
    se fait en temps constant, et toutes sont faites.
    """
    if len(code) != CODE_CHIFFRES or not code.isdigit():
        return None
    trouve: int | None = None
    for pas in sorted(attendus):
        if hmac.compare_digest(code.encode(), attendus[pas].encode()) and pas > dernier_pas:
            trouve = pas
    return trouve


@dataclass
class Session:
    """Une session côté serveur. Le navigateur n'en détient que l'identifiant."""

    identifiant: str
    csrf: str
    authentifiee: bool
    creee_le: datetime
    vue_le: datetime
    role: Role | None = None

    def expiree(self, maintenant: datetime, inactivite: timedelta, duree_max: timedelta) -> bool:
        return maintenant - self.vue_le > inactivite or maintenant - self.creee_le > duree_max

    def jeton_valide(self, propose: str) -> bool:
        return bool(propose) and hmac.compare_digest(self.csrf.encode(), propose.encode())


@dataclass(frozen=True)
class EntreeJournal:
    instant: datetime
    evenement: str
    resultat: str
    adresse: str
    objet: str = ""
    compte: str = ""


class DepotSecurite(Protocol):
    """Port de persistance : ce qui doit survivre à un redémarrage."""

    def echecs(self, cle: str, depuis: datetime) -> int: ...

    def note_echec(self, cle: str, instant: datetime) -> None: ...

    def efface_echecs(self, cle: str) -> None: ...

    def dernier_pas(self, role: Role) -> int: ...

    def consomme_pas(self, role: Role, pas: int) -> bool: ...

    def journalise(self, entree: EntreeJournal) -> None: ...

    def journal(self, limite: int) -> list[EntreeJournal]: ...
