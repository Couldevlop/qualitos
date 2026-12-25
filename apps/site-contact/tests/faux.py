"""Doublures partagées : dépôts en mémoire et horloge réglable."""

from __future__ import annotations

import uuid
from dataclasses import replace
from datetime import datetime, timedelta, timezone

from app.admin.domaine import EntreeJournal, Role
from app.devis.domaine import DemandeDevis, Dossier, Filtre, IssueAlerte
from app.erreurs import DepotIndisponible

DEVIS = {
    "nom": "Claire Vidal",
    "fonction": "Directrice qualité",
    "courriel": "claire@fonderie.fr",
    "telephone": "0601020304",
    "organisation": "Fonderie du Nord",
    "pays": "France",
    "type_organisation": "pme",
    "secteur": "industrie",
    "effectif": "50-249",
    "sites": "2",
    "pays_sites": "France, Belgique",
    "certifie": "oui",
    "certifications": ["iso9001", "iso14001"],
    "certifications_autre": "",
    "organisme": "Organisme X",
    "visees": ["iatf16949"],
    "visees_autre": "",
    "echeance": "6-12",
    "offre": "industrie",
    "contributeurs": "40",
    "lecteurs": "300",
    "deploiement": "heberge",
    "reprise": "oui",
    "reprise_types": ["documents", "audits"],
    "reprise_volume": "environ 1 500 documents",
    "formations": ["administrateurs", "auditeurs"],
    "outils": "Un tableur partagé",
    "sso": "nsp",
    "demarrage": "3-6",
    "budget": "exercice_suivant",
    "commentaire": "Nous visons l'IATF en 2027.",
    "consentement": True,
}


class HorlogeUtc:
    def __init__(self, depart: datetime = datetime(2026, 12, 15, 10, 0, tzinfo=timezone.utc)) -> None:
        self.instant = depart

    def __call__(self) -> datetime:
        return self.instant

    def avance(self, **duree: float) -> None:
        self.instant += timedelta(**duree)


class DepotDevisMemoire:
    def __init__(self, panne: bool = False) -> None:
        self.dossiers: dict[str, Dossier] = {}
        self.panne = panne

    def _verifie(self) -> None:
        if self.panne:
            raise DepotIndisponible("panne simulée")

    def enregistre(self, demande: DemandeDevis, recue_le: datetime) -> str:
        self._verifie()
        identifiant = str(uuid.uuid4())
        self.dossiers[identifiant] = Dossier(identifiant, recue_le, "nouveau", "", demande)
        return identifiant

    def liste(self, filtre: Filtre, limite: int) -> list[Dossier]:
        self._verifie()
        retenus = [d for d in self.dossiers.values()
                   if (not filtre.statut or d.statut == filtre.statut)
                   and (not filtre.offre or d.demande.offre == filtre.offre)
                   and (not filtre.du or d.recue_le >= filtre.du)
                   and (not filtre.au or d.recue_le < filtre.au)]
        return sorted(retenus, key=lambda d: d.recue_le, reverse=True)[:limite]

    def lis(self, identifiant: str) -> Dossier | None:
        self._verifie()
        return self.dossiers.get(identifiant)

    def suit(self, identifiant: str, statut: str, note: str, le: datetime) -> bool:
        self._verifie()
        if identifiant not in self.dossiers:
            return False
        self.dossiers[identifiant] = replace(self.dossiers[identifiant], statut=statut, note=note)
        return True

    def note_alerte(self, identifiant: str, issue: IssueAlerte) -> None:
        self._verifie()
        self.dossiers[identifiant] = replace(self.dossiers[identifiant], alerte=issue)

    def purge(self, avant: datetime) -> int:
        self._verifie()
        anciens = [k for k, d in self.dossiers.items() if d.recue_le < avant]
        for k in anciens:
            del self.dossiers[k]
        return len(anciens)


class DepotSecuriteMemoire:
    def __init__(self) -> None:
        self.echecs_notes: list[tuple[str, datetime]] = []
        self.pas_par_compte: dict[Role, int] = {}
        self.entrees: list[EntreeJournal] = []
        self.panne = False

    def echecs(self, cle: str, depuis: datetime) -> int:
        if self.panne:
            raise DepotIndisponible("panne simulée")
        return sum(1 for c, i in self.echecs_notes if c == cle and i >= depuis)

    def note_echec(self, cle: str, instant: datetime) -> None:
        self.echecs_notes.append((cle, instant))

    def efface_echecs(self, cle: str) -> None:
        self.echecs_notes = [(c, i) for c, i in self.echecs_notes if c != cle]

    def dernier_pas(self, role: Role) -> int:
        return self.pas_par_compte.get(role, 0)

    def consomme_pas(self, role: Role, pas: int) -> bool:
        if pas <= self.pas_par_compte.get(role, 0):
            return False
        self.pas_par_compte[role] = pas
        return True

    def journalise(self, entree: EntreeJournal) -> None:
        if self.panne:
            raise DepotIndisponible("panne simulée")
        self.entrees.append(entree)

    def journal(self, limite: int) -> list[EntreeJournal]:
        if self.panne:
            raise DepotIndisponible("panne simulée")
        return list(reversed(self.entrees))[:limite]
