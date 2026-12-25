"""Les adaptateurs de l'administration : Argon2id, TOTP, PostgreSQL, configuration."""

from __future__ import annotations

import base64
import binascii
import os
import threading
from dataclasses import dataclass
from datetime import datetime

import pyotp
from argon2 import PasswordHasher
from argon2.exceptions import InvalidHashError, VerificationError, VerifyMismatchError

from ..base import Base
from ..erreurs import DepotIndisponible
from .domaine import EntreeJournal, Role

# 160 bits : la longueur de secret que recommande la RFC 4226 (§4, R6).
SECRET_OTP_MIN_OCTETS = 20


@dataclass(frozen=True)
class ReglagesAdmin:
    identifiant: str
    hache: str
    secret_otp: str

    @staticmethod
    def depuis_environnement(prefixe: str = "SITE_ADMIN") -> "ReglagesAdmin | None":
        """None si le compte n'est pas configuré : l'administration est alors fermée.

        Un secret TOTP trop court ou illisible ferme aussi la porte, plutôt que
        de laisser un second facteur affaibli.
        """
        identifiant = os.environ.get(f"{prefixe}_IDENTIFIANT", "")
        hache = os.environ.get(f"{prefixe}_HACHE", "")
        secret = os.environ.get(f"{prefixe}_TOTP", "").strip().replace(" ", "").upper()
        if not (identifiant and hache.startswith("$argon2id$") and secret_otp_valide(secret)):
            return None
        return ReglagesAdmin(identifiant, hache, secret)


def secret_otp_valide(secret: str) -> bool:
    try:
        octets = base64.b32decode(secret + "=" * (-len(secret) % 8))
    except (binascii.Error, ValueError):
        return False
    return len(octets) >= SECRET_OTP_MIN_OCTETS


class VerificateurArgon2:
    """Argon2id, vérifications SÉRIALISÉES.

    Chaque vérification réserve la mémoire du paramétrage (64 Mio par défaut
    pour argon2-cffi). Le service partage 256 Mio avec le formulaire public :
    deux vérifications à la fois sont le maximum qu'on puisse se permettre, une
    seule est le choix sûr. Le verrou fait la queue au lieu de la mémoire, et
    il est commun à tous les comptes : un verrou par instance en autoriserait
    une par compte.

    La file elle-même est bornée : chaque fil en attente tient un fil du service
    et la requête qu'il porte. Au-delà de `ATTENTE_MAX` vérifications en cours
    ou en attente, toutes instances confondues, la suivante est refusée tout de
    suite par `DepotIndisponible` (la page de connexion répond déjà 503) plutôt
    que de grossir la file sans fin sous un afflux de tentatives.
    """

    ATTENTE_MAX = 4
    _verrou = threading.Lock()
    _admission = threading.BoundedSemaphore(ATTENTE_MAX)

    def __init__(self, hache: str) -> None:
        self._hache = hache
        self._hacheur = PasswordHasher()

    def verifie(self, mot_de_passe: str) -> bool:
        if not self._admission.acquire(blocking=False):
            raise DepotIndisponible("trop de vérifications de mot de passe en attente")
        try:
            with self._verrou:
                try:
                    return self._hacheur.verify(self._hache, mot_de_passe)
                except (VerifyMismatchError, VerificationError, InvalidHashError):
                    return False
        finally:
            self._admission.release()


class OtpPyotp:
    """RFC 6238 : SHA-1, 6 chiffres, pas de 30 s — ce qu'attend toute application d'authentification."""

    def __init__(self, secret: str) -> None:
        self._totp = pyotp.TOTP(secret)

    def code_au_pas(self, pas: int) -> str:
        return self._totp.at(pas * self._totp.interval)


class DepotSecuritePostgres:
    def __init__(self, base: Base) -> None:
        self._base = base

    def echecs(self, cle: str, depuis: datetime) -> int:
        with self._base.connexion() as cnx:
            ligne = cnx.execute("SELECT count(*) FROM admin_echecs WHERE cle = %s AND instant >= %s",
                                (cle, depuis)).fetchone()
        return int(ligne[0]) if ligne else 0

    def note_echec(self, cle: str, instant: datetime) -> None:
        with self._base.connexion() as cnx:
            cnx.execute("INSERT INTO admin_echecs (cle, instant) VALUES (%s, %s)", (cle, instant))
            # Le ménage : au-delà d'un jour, un échec ne compte plus pour aucun verrou.
            cnx.execute("DELETE FROM admin_echecs WHERE instant < %s::timestamptz - interval '1 day'",
                        (instant,))

    def efface_echecs(self, cle: str) -> None:
        with self._base.connexion() as cnx:
            cnx.execute("DELETE FROM admin_echecs WHERE cle = %s", (cle,))

    def dernier_pas(self, role: Role) -> int:
        with self._base.connexion() as cnx:
            ligne = cnx.execute("SELECT dernier_pas FROM admin_otp_comptes WHERE compte = %s",
                                (role.value,)).fetchone()
        return int(ligne[0]) if ligne else 0

    def consomme_pas(self, role: Role, pas: int) -> bool:
        """Atomique : la mise à jour n'a lieu que si le pas est neuf, pour ce compte."""
        with self._base.connexion() as cnx:
            curseur = cnx.execute("UPDATE admin_otp_comptes SET dernier_pas = %s "
                                  "WHERE compte = %s AND dernier_pas < %s", (pas, role.value, pas))
            return curseur.rowcount == 1

    def journalise(self, entree: EntreeJournal) -> None:
        with self._base.connexion() as cnx:
            cnx.execute("INSERT INTO admin_journal (instant, evenement, resultat, adresse, objet, compte) "
                        "VALUES (%s, %s, %s, %s, %s, %s)",
                        (entree.instant, entree.evenement, entree.resultat, entree.adresse, entree.objet,
                         entree.compte))

    def journal(self, limite: int) -> list[EntreeJournal]:
        with self._base.connexion() as cnx:
            lignes = cnx.execute("SELECT instant, evenement, resultat, adresse, objet, compte FROM admin_journal "
                                 "ORDER BY id DESC LIMIT %s", (limite,)).fetchall()
        return [EntreeJournal(*ligne) for ligne in lignes]
