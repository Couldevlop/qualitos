"""Les cas d'usage de la demande de devis : recevoir, suivre, exporter, oublier.

Classe simple, sans cadre : le dépôt, l'expéditeur et l'horloge entrent par le
constructeur. C'est ce qui permet de tester chaque règle sans base ni relais.
"""

from __future__ import annotations

import csv
import io
import logging
from datetime import datetime, timedelta, timezone
from typing import Callable

from ..courriel import EnvoiImpossible, Expediteur
from ..erreurs import DepotIndisponible
from .domaine import (
    OFFRES,
    STATUTS,
    DemandeDevis,
    DepotDevis,
    Dossier,
    Filtre,
    IssueAlerte,
    verifie_suivi,
)

journal = logging.getLogger("site-contact.devis")

LISTE_MAX = 500

# Un tableur exécute une cellule qui commence par l'un de ces caractères comme
# une formule (« =HYPERLINK(…) », « @SUM(…) ») : c'est l'injection CSV. Le texte
# vient d'un inconnu ; on le neutralise par une apostrophe, que le tableur
# affiche comme du texte.
_DEBUTS_DE_FORMULE = ("=", "+", "-", "@", "\t", "\r")


def cellule(valeur: object) -> str:
    texte = "" if valeur is None else str(valeur)
    if texte.startswith(_DEBUTS_DE_FORMULE):
        return "'" + texte
    return texte


class ServiceDevis:
    def __init__(self, depot: DepotDevis, expediteur: Expediteur,
                 horloge: Callable[[], datetime], conservation_jours: int | None) -> None:
        self._depot = depot
        self._expediteur = expediteur
        self._horloge = horloge
        self._conservation = conservation_jours

    def recois(self, demande: DemandeDevis) -> str | None:
        """Enregistre, puis prévient l'équipe ; rend l'identifiant, ou None.

        L'ordre compte : une fois la demande en base, elle n'est plus perdue,
        même si le relais de courriel refuse — l'échec est journalisé et noté sur
        la demande, qui reste sur la page d'administration ; le visiteur n'a rien
        à refaire. Un envoi réussi est noté de même, avec sa date.

        Si la base est indisponible, le courriel part quand même : la demande
        n'est pas conservée, mais elle n'est pas perdue. Ce n'est que si NI la
        base NI le relais ne l'acceptent que l'appelant reçoit un échec.
        """
        identifiant: str | None = None
        try:
            identifiant = self._depot.enregistre(demande, self._horloge())
        except DepotIndisponible as echec:
            journal.error("devis non enregistré (%s), envoi du courriel seul", echec)
        try:
            self._expediteur.envoie(demande)
        except EnvoiImpossible as echec:
            if identifiant is None:
                raise
            journal.error("devis enregistré, courriel non parti : %s", echec)
            self._note_alerte(identifiant, IssueAlerte.echec(self._horloge(), echec.motif))
        else:
            # L'identifiant seul : ni le nom ni l'adresse du prospect (§22-9).
            journal.info("devis %s : courriel d'alerte envoyé", identifiant or "non enregistré")
            if identifiant is not None:
                self._note_alerte(identifiant, IssueAlerte.envoyee(self._horloge()))
        if identifiant is not None:
            self.purge()
        return identifiant

    def _note_alerte(self, identifiant: str, issue: IssueAlerte) -> None:
        """Note l'issue de l'alerte sur la demande, sans jamais faire échouer la réception.

        La demande est déjà en base et le visiteur a sa réponse : si la base
        tombe entre-temps, l'issue reste « inconnue » et le journal le dit.
        """
        try:
            self._depot.note_alerte(identifiant, issue)
        except DepotIndisponible as echec:
            journal.error("devis %s : issue du courriel d'alerte non notée (%s)", identifiant, echec)

    def purge(self) -> int:
        """Efface les demandes plus anciennes que la durée de conservation.

        Aucune durée par défaut : elle est fixée par le responsable du
        traitement (variable DEVIS_CONSERVATION_JOURS). Tant qu'elle ne l'est
        pas, rien n'est effacé — et le démarrage le signale.
        """
        if not self._conservation:
            return 0
        effacees = self._depot.purge(self._horloge() - timedelta(days=self._conservation))
        if effacees:
            journal.info("%d demande(s) de devis effacée(s) au terme de leur conservation", effacees)
        return effacees

    def liste(self, filtre: Filtre) -> list[Dossier]:
        return self._depot.liste(filtre, LISTE_MAX)

    def lis(self, identifiant: str) -> Dossier | None:
        return self._depot.lis(identifiant)

    def suis(self, identifiant: str, statut: str, note: str) -> bool:
        verifie_suivi(statut, note)
        return self._depot.suit(identifiant, statut, note, self._horloge())

    def export_csv(self, filtre: Filtre) -> tuple[str, int]:
        """Le tableau des demandes, une ligne par demande, cellules neutralisées.

        Point-virgule et marque d'ordre des octets : c'est ce qu'un tableur
        réglé en français ouvre sans assistant d'importation.
        """
        dossiers = self.liste(filtre)
        sortie = io.StringIO()
        ecrivain = csv.writer(sortie, delimiter=";", quoting=csv.QUOTE_MINIMAL, lineterminator="\r\n")
        entetes = ["Reçue le", "Statut", "Note interne"]
        premiere = True
        for dossier in dossiers:
            champs = [(f"{titre} — {intitule}", valeur)
                      for titre, lignes in dossier.demande.sections()
                      for intitule, valeur in lignes]
            if premiere:
                ecrivain.writerow([cellule(e) for e in entetes + [c for c, _ in champs]])
                premiere = False
            ecrivain.writerow([cellule(v) for v in (
                dossier.recue_le.strftime("%Y-%m-%d %H:%M"),
                STATUTS[dossier.statut], dossier.note,
                *[valeur for _, valeur in champs])])
        if premiere:
            ecrivain.writerow([cellule(e) for e in entetes])
        return "﻿" + sortie.getvalue(), len(dossiers)


def filtre_depuis(statut: str, offre: str, du: str, au: str) -> Filtre:
    """Les filtres de la liste, lus depuis l'adresse ; une valeur inconnue est ignorée."""
    def date(texte: str, fin: bool) -> datetime | None:
        try:
            jour = datetime.strptime(texte, "%Y-%m-%d").replace(tzinfo=timezone.utc)
        except ValueError:
            return None
        return jour + timedelta(days=1) if fin else jour

    return Filtre(
        statut=statut if statut in STATUTS else "",
        offre=offre if offre in OFFRES else "",
        du=date(du, False),
        au=date(au, True),
    )
