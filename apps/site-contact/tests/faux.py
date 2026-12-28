"""Doublures partagées : dépôts en mémoire et horloge réglable."""

from __future__ import annotations

import uuid
from dataclasses import replace
from datetime import datetime, timedelta, timezone

from app.admin.domaine import EntreeJournal, Role
from app.articles.domaine import (IMAGES_DEPOSEES_MAX, REFUS_IMAGES, 
    PAR_PAGE, REFUS_SUPPRESSION, AdresseDejaPrise, Article, ArticleIntrouvable, ArticleInvalide, ConflitDeVersion, Contenu, Fichier,
    PlaceEpuisee, nom_du_fichier,
)
from app.articles.fichiers import MORCEAU, TOTAL_MAX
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


class DepotArticlesMemoire:
    """Même contrat que le dépôt PostgreSQL ; les règles de base sont prouvées contre la vraie base."""

    def __init__(self, total_max: int = TOTAL_MAX, panne: bool = False) -> None:
        self.articles: dict[str, Article] = {}
        # (article, genre) -> (identifiant du fichier, type, octets)
        self.fichiers: dict[tuple[str, str], tuple[str, str, bytes]] = {}
        # identifiant de l'image -> (article, type, octets)
        self.images: dict[str, tuple[str, str, bytes]] = {}
        self.total_max = total_max
        self.panne = panne

    def _verifie(self) -> None:
        if self.panne:
            raise DepotIndisponible("panne simulée")

    def _avec_fichiers(self, a: Article) -> Article:
        return replace(a, image=self._id(a.identifiant, "image"), pdf=self._id(a.identifiant, "pdf"),
                       images=frozenset(i for i, f in self.images.items() if f[0] == a.identifiant))

    def _id(self, article: str, genre: str) -> str | None:
        f = self.fichiers.get((article, genre))
        return f[0] if f else None

    def _adresse_libre(self, adresse: str, sauf: str | None) -> None:
        if adresse and any(a.contenu.adresse == adresse and k != sauf for k, a in self.articles.items()):
            raise AdresseDejaPrise(adresse)

    def _existant(self, identifiant: str, version: int | None = None) -> Article:
        a = self.articles.get(identifiant)
        if a is None:
            raise ArticleIntrouvable(identifiant)
        if version is not None and a.version != version:
            raise ConflitDeVersion(identifiant)
        return a

    def cree(self, contenu: Contenu) -> Article:
        self._verifie()
        self._adresse_libre(contenu.adresse, None)
        a = Article(str(uuid.uuid4()), contenu, None, False, 1, None, None)
        self.articles[a.identifiant] = a
        return a

    def lis(self, identifiant: str) -> Article | None:
        self._verifie()
        a = self.articles.get(identifiant)
        return self._avec_fichiers(a) if a else None

    def liste(self) -> list[Article]:
        self._verifie()
        return [self._avec_fichiers(a) for a in self.articles.values()]

    def ecrit(self, article: Article, version: int) -> Article:
        self._verifie()
        self._existant(article.identifiant, version)
        self._adresse_libre(article.contenu.adresse, article.identifiant)
        self.articles[article.identifiant] = replace(article, version=version + 1)
        return self._avec_fichiers(self.articles[article.identifiant])

    def supprime(self, identifiant: str, version: int, maintenant: datetime) -> None:
        self._verifie()
        a = self._existant(identifiant, version)
        if a.publie_le is not None and a.publie_le <= maintenant:
            raise ArticleInvalide(REFUS_SUPPRESSION)
        del self.articles[identifiant]
        for cle in [k for k in self.fichiers if k[0] == identifiant]:
            del self.fichiers[cle]

    def depose(self, identifiant: str, version: int, genre: str, type_mime: str, octets: bytes) -> Article:
        self._verifie()
        a = self._existant(identifiant, version)
        autres = sum(len(f[2]) for k, f in self.fichiers.items() if k != (identifiant, genre))
        if autres + len(octets) > self.total_max:
            raise PlaceEpuisee()
        self.fichiers[(identifiant, genre)] = (str(uuid.uuid4()), type_mime, octets)
        self.articles[identifiant] = replace(a, version=version + 1)
        return self._avec_fichiers(self.articles[identifiant])

    def enleve(self, identifiant: str, genre: str) -> Article:
        self._verifie()
        a = self._existant(identifiant)
        if self.fichiers.pop((identifiant, genre), None) is not None:
            self.articles[identifiant] = replace(a, version=a.version + 1)
        return self._avec_fichiers(self.articles[identifiant])

    def depose_image(self, identifiant: str, type_mime: str, octets: bytes) -> str:
        self._verifie()
        self._existant(identifiant)
        if sum(f[0] == identifiant for f in self.images.values()) >= IMAGES_DEPOSEES_MAX:
            raise ArticleInvalide(REFUS_IMAGES)
        if sum(len(f[2]) for f in [*self.fichiers.values(), *self.images.values()]) + len(octets) > self.total_max:
            raise PlaceEpuisee()
        image = str(uuid.uuid4())
        self.images[image] = (identifiant, type_mime, octets)
        return image

    def image_admin(self, identifiant: str, image: str) -> Fichier | None:
        self._verifie()
        trouvee = self.images.get(image)
        if trouvee is None or trouvee[0] != identifiant:
            return None
        return self._en_fichier(image, trouvee[1], trouvee[2], identifiant)

    def dernier_public(self, maintenant: datetime) -> Article | None:
        self._verifie()
        return next(iter(self._sortis(maintenant)), None)

    def _sortis(self, maintenant: datetime) -> list[Article]:
        sortis = [a for a in self.articles.values()
                  if a.publie_le is not None and a.publie_le <= maintenant and not a.retire]
        return sorted((self._avec_fichiers(a) for a in sortis),
                      key=lambda a: (-a.publie_le.timestamp(), a.identifiant))

    def public(self, adresse: str, maintenant: datetime) -> Article | None:
        self._verifie()
        return next((a for a in self._sortis(maintenant) if a.contenu.adresse == adresse), None)

    def publics(self, maintenant: datetime, page: int) -> tuple[list[Article], int]:
        self._verifie()
        sortis = self._sortis(maintenant)
        pages = max(1, -(-len(sortis) // PAR_PAGE))
        if page < 1 or page > pages:
            return [], pages
        return sortis[(page - 1) * PAR_PAGE: page * PAR_PAGE], pages

    def tous_publics(self, maintenant: datetime) -> list[Article]:
        self._verifie()
        return self._sortis(maintenant)

    def _fichier(self, article: str, genre: str) -> Fichier | None:
        f = self.fichiers.get((article, genre))
        if f is None:
            return None
        return self._en_fichier(*f, article)

    def _en_fichier(self, identifiant: str, type_mime: str, octets: bytes, article: str) -> Fichier:
        return Fichier(identifiant, type_mime, len(octets),
                       nom_du_fichier(self.articles[article].contenu.adresse, type_mime),
                       lambda: iter([octets[i:i + MORCEAU] for i in range(0, len(octets), MORCEAU)]))

    def fichier_public(self, identifiant: str, maintenant: datetime) -> Fichier | None:
        self._verifie()
        for a in self._sortis(maintenant):
            for genre in ("image", "pdf"):
                f = self._fichier(a.identifiant, genre)
                if f and f.identifiant == identifiant:
                    return f
            if identifiant in a.images and identifiant in a.contenu.texte:
                return self.image_admin(a.identifiant, identifiant)
        return None

    def fichier_admin(self, identifiant: str, genre: str) -> Fichier | None:
        self._verifie()
        return self._fichier(identifiant, genre) if identifiant in self.articles else None
