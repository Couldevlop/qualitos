"""Les cas d'usage des articles : rédiger, publier, déposer des fichiers, servir le public.

Classe simple, sans cadre : le dépôt et l'horloge entrent par le constructeur.
Les règles d'état vivent sur l'article (domaine) ; ici on lit, on applique, on
écrit — et la version attendue par l'appelant garde la main sur toute écriture.
"""

from __future__ import annotations

from datetime import datetime
from typing import Callable

from .domaine import (
    Article,
    ArticleIntrouvable,
    ArticleInvalide,
    ConflitDeVersion,
    Contenu,
    DepotArticles,
    Etat,
    REFUS_SUPPRESSION,
    Fichier,
)
from .fichiers import type_du_fichier

GENRES = ("image", "pdf")

# Un dépôt lit l'article, puis écrit sous sa version : si quelqu'un l'a modifié entre-temps,
# on relit et on recommence quelques fois avant de rendre le conflit.
_ESSAIS_DE_DEPOT = 3


class ServiceArticles:
    def __init__(self, depot: DepotArticles, horloge: Callable[[], datetime]) -> None:
        self._depot = depot
        self._horloge = horloge

    # --- rédaction -------------------------------------------------------------

    def cree(self, contenu: Contenu) -> Article:
        # Un brouillon ne demande que le bon format : la règle est celle de `modifie`.
        Article("", contenu, None, False, 0, None, None).modifie(contenu, self._horloge())
        return self._depot.cree(contenu)

    def lis(self, identifiant: str) -> Article | None:
        return self._depot.lis(identifiant)

    def liste(self) -> list[Article]:
        return self._depot.liste()

    def etat(self, article: Article) -> Etat:
        return article.etat(self._horloge())

    def _article(self, identifiant: str, version: int) -> Article:
        article = self._depot.lis(identifiant)
        if article is None:
            raise ArticleIntrouvable(identifiant)
        if article.version != version:
            raise ConflitDeVersion(identifiant)
        return article

    def modifie(self, identifiant: str, version: int, contenu: Contenu) -> Article:
        article = self._article(identifiant, version)
        return self._depot.ecrit(article.modifie(contenu, self._horloge()), version)

    # --- cycle de vie ----------------------------------------------------------

    def publie(self, identifiant: str, version: int, quand: datetime | None) -> Article:
        """Publie maintenant (`quand` absent) ou programme ; un article programmé peut être reprogrammé."""
        article = self._article(identifiant, version)
        maintenant = self._horloge()
        return self._depot.ecrit(article.publie(quand or maintenant, maintenant), version)

    def deprogramme(self, identifiant: str, version: int) -> Article:
        article = self._article(identifiant, version)
        return self._depot.ecrit(article.deprogramme(self._horloge()), version)

    def retire(self, identifiant: str, version: int) -> Article:
        article = self._article(identifiant, version)
        return self._depot.ecrit(article.retire_du_site(self._horloge()), version)

    def republie(self, identifiant: str, version: int) -> Article:
        article = self._article(identifiant, version)
        return self._depot.ecrit(article.republie(self._horloge()), version)

    def supprime(self, identifiant: str, version: int) -> None:
        article = self._article(identifiant, version)
        maintenant = self._horloge()
        if not article.supprimable(maintenant):
            raise ArticleInvalide(REFUS_SUPPRESSION)
        # Le dépôt refuse à son tour si la date passe entre ce contrôle et l'effacement.
        self._depot.supprime(identifiant, version, maintenant)

    # --- fichiers --------------------------------------------------------------

    def depose(self, identifiant: str, genre: str, octets: bytes) -> Article:
        type_mime = type_du_fichier(octets, genre)
        for essai in range(_ESSAIS_DE_DEPOT):
            article = self._depot.lis(identifiant)
            if article is None:
                raise ArticleIntrouvable(identifiant)
            # Une image sur un article visible sans texte de remplacement le laisserait
            # incomplet : on la refuse tant que le texte n'est pas saisi.
            if genre == "image" and not article.contenu.alt.strip() \
                    and article.etat(self._horloge()) in (Etat.PROGRAMME, Etat.PUBLIE):
                raise ArticleInvalide({"alt": "Le texte de remplacement de l'image est obligatoire."})
            try:
                return self._depot.depose(identifiant, article.version, genre, type_mime, octets)
            except ConflitDeVersion:
                if essai == _ESSAIS_DE_DEPOT - 1:
                    raise
        raise AssertionError("inatteignable")  # pragma: no cover

    def enleve(self, identifiant: str, genre: str) -> Article:
        if genre not in GENRES:
            raise ValueError(f"genre de fichier inconnu : {genre!r}")
        return self._depot.enleve(identifiant, genre)

    def fichier_admin(self, identifiant: str, genre: str) -> Fichier | None:
        return self._depot.fichier_admin(identifiant, genre)

    # --- le public -------------------------------------------------------------

    def public(self, adresse: str) -> Article | None:
        return self._depot.public(adresse, self._horloge())

    def publics(self, page: int) -> tuple[list[Article], int]:
        return self._depot.publics(self._horloge(), page)

    def tous_publics(self) -> list[Article]:
        return self._depot.tous_publics(self._horloge())

    def fichier_public(self, identifiant: str) -> Fichier | None:
        return self._depot.fichier_public(identifiant, self._horloge())
