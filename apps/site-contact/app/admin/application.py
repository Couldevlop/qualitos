"""Les cas d'usage de l'administration : se connecter, tenir une session, tracer.

La connexion exige, en UN SEUL envoi, l'identifiant, le mot de passe et le code
à usage unique. Les trois sont vérifiés à chaque tentative et le refus ne dit
jamais lequel était faux : un formulaire en deux temps, qui demanderait le code
après avoir accepté le mot de passe, apprendrait à l'attaquant que le mot de
passe est le bon. Aucune session authentifiée n'existe tant que les deux
facteurs n'ont pas été prouvés ensemble.
"""

from __future__ import annotations

import enum
import hmac
import secrets
import threading
from datetime import datetime, timedelta
from typing import Callable, Protocol

from .domaine import (
    TOLERANCE_PAS,
    DepotSecurite,
    EntreeJournal,
    PolitiqueVerrou,
    Session,
    pas_accepte,
    tronque_adresse,
)

PERIODE_OTP_S = 30
CLE_GLOBALE = "*"


class VerificateurMotDePasse(Protocol):
    def verifie(self, mot_de_passe: str) -> bool: ...


class GenerateurOtp(Protocol):
    def code_au_pas(self, pas: int) -> str: ...


class Issue(enum.Enum):
    ACCEPTEE = "acceptée"
    REFUSEE = "refusée"
    VERROUILLEE = "verrouillée"


class ServiceConnexion:
    def __init__(self, identifiant: str, mot_de_passe: VerificateurMotDePasse,
                 otp: GenerateurOtp, depot: DepotSecurite,
                 horloge: Callable[[], datetime],
                 politique: PolitiqueVerrou = PolitiqueVerrou()) -> None:
        self._identifiant = identifiant
        self._mot_de_passe = mot_de_passe
        self._otp = otp
        self._depot = depot
        self._horloge = horloge
        self._politique = politique

    def connecte(self, identifiant: str, mot_de_passe: str, code: str, adresse: str) -> Issue:
        maintenant = self._horloge()
        reseau = tronque_adresse(adresse)
        p = self._politique

        # Le verrou AVANT toute vérification : un réseau verrouillé ne fait plus
        # travailler Argon2, qui est précisément coûteux en mémoire et en temps.
        if p.verrouille(self._depot.echecs(reseau, maintenant - p.fenetre_adresse),
                        self._depot.echecs(CLE_GLOBALE, maintenant - p.fenetre_globale)):
            self.trace("connexion", "verrouillée", adresse)
            return Issue.VERROUILLEE

        # Les trois vérifications sont faites, quelle que soit la première qui
        # échoue : la durée de la réponse ne dit pas laquelle était fausse.
        identifiant_ok = hmac.compare_digest(identifiant.encode(), self._identifiant.encode())
        mot_de_passe_ok = self._mot_de_passe.verifie(mot_de_passe)
        pas_courant = int(maintenant.timestamp()) // PERIODE_OTP_S
        attendus = {pas: self._otp.code_au_pas(pas)
                    for pas in range(pas_courant - TOLERANCE_PAS, pas_courant + TOLERANCE_PAS + 1)}
        pas = pas_accepte(code.strip(), attendus, self._depot.dernier_pas())

        # Le pas n'est consommé que si TOUT est juste : un code valide accompagné
        # d'un mauvais mot de passe ne doit pas brûler le code du titulaire.
        # La consommation est atomique en base ; perdue face à une requête
        # concurrente qui présentait le même code, la tentative échoue.
        if identifiant_ok and mot_de_passe_ok and pas is not None and self._depot.consomme_pas(pas):
            self._depot.efface_echecs(reseau)
            self.trace("connexion", "acceptée", adresse)
            return Issue.ACCEPTEE

        self._depot.note_echec(reseau, maintenant)
        self._depot.note_echec(CLE_GLOBALE, maintenant)
        self.trace("connexion", "refusée", adresse)
        return Issue.REFUSEE

    def trace(self, evenement: str, resultat: str, adresse: str, objet: str = "") -> None:
        """Qui (le réseau d'origine), quoi, quand. Jamais le contenu d'une demande."""
        self._depot.journalise(EntreeJournal(self._horloge(), evenement, resultat,
                                             tronque_adresse(adresse), objet))

    def journal(self, limite: int = 200) -> list[EntreeJournal]:
        return self._depot.journal(limite)


class Sessions:
    """Les sessions, en mémoire du processus (le service tourne en UN exemplaire).

    Un redémarrage déconnecte : c'est le bon sens de l'erreur. Les sessions
    anonymes (celles qui portent seulement le jeton du formulaire de connexion)
    sont bornées en nombre, pour que l'affichage répété de la page de connexion
    ne fasse pas grossir la mémoire sans fin.
    """

    MAX_ANONYMES = 500

    def __init__(self, horloge: Callable[[], datetime], inactivite: timedelta,
                 duree_max: timedelta, inactivite_anonyme: timedelta = timedelta(minutes=10)) -> None:
        self._horloge = horloge
        self._inactivite = inactivite
        self._duree_max = duree_max
        self._inactivite_anonyme = inactivite_anonyme
        self._sessions: dict[str, Session] = {}
        self._verrou = threading.Lock()

    def _nouvelle(self, authentifiee: bool) -> Session:
        maintenant = self._horloge()
        session = Session(secrets.token_urlsafe(32), secrets.token_urlsafe(32),
                          authentifiee, maintenant, maintenant)
        self._sessions[session.identifiant] = session
        return session

    def _menage(self) -> None:
        maintenant = self._horloge()
        for cle, s in list(self._sessions.items()):
            if self._est_expiree(s, maintenant):
                del self._sessions[cle]
        anonymes = [s for s in self._sessions.values() if not s.authentifiee]
        if len(anonymes) >= self.MAX_ANONYMES:
            for s in sorted(anonymes, key=lambda s: s.vue_le)[: len(anonymes) - self.MAX_ANONYMES + 1]:
                del self._sessions[s.identifiant]

    def _est_expiree(self, session: Session, maintenant: datetime) -> bool:
        if session.authentifiee:
            return session.expiree(maintenant, self._inactivite, self._duree_max)
        return session.expiree(maintenant, self._inactivite_anonyme, self._inactivite_anonyme)

    def anonyme(self) -> Session:
        with self._verrou:
            self._menage()
            return self._nouvelle(False)

    def ouvre(self, ancienne: str | None) -> Session:
        """La session authentifiée, sous un identifiant NEUF (fixation de session)."""
        with self._verrou:
            if ancienne:
                self._sessions.pop(ancienne, None)
            return self._nouvelle(True)

    def trouve(self, identifiant: str | None, authentifiee: bool) -> Session | None:
        if not identifiant:
            return None
        with self._verrou:
            session = self._sessions.get(identifiant)
            if session is None:
                return None
            maintenant = self._horloge()
            if self._est_expiree(session, maintenant):
                del self._sessions[identifiant]
                return None
            if session.authentifiee != authentifiee:
                return None
            session.vue_le = maintenant
            return session

    def ferme(self, identifiant: str | None) -> None:
        if identifiant:
            with self._verrou:
                self._sessions.pop(identifiant, None)
