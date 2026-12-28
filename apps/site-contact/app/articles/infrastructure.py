"""Le dépôt PostgreSQL des articles et de leurs fichiers.

Requêtes paramétrées uniquement. Les requêtes de liste ne touchent jamais la
colonne `octets` : un fichier ne se lit que par tranches, chacune dans sa propre
connexion brève, pour qu'un lecteur lent ne retienne pas une transaction.
"""

from __future__ import annotations

import uuid
from datetime import datetime
from typing import Iterator

import psycopg
from psycopg.errors import UniqueViolation

from ..base import Base
from ..erreurs import DepotIndisponible
from .conversion import convertis
from .domaine import (
    IMAGES_DEPOSEES_MAX,
    PAR_PAGE,
    AdresseDejaPrise,
    Article,
    REFUS_IMAGES,
    REFUS_SUPPRESSION,
    ArticleIntrouvable,
    ArticleInvalide,
    ConflitDeVersion,
    Contenu,
    Fichier,
    PlaceEpuisee,
    nom_du_fichier,
)
from .fichiers import MORCEAU, TOTAL_MAX

# Verrou consultatif qui sérialise les dépôts : sans lui, deux dépôts simultanés
# liraient le même total et dépasseraient ensemble le plafond.
CLE_VERROU = 0x5152_4152_5449  # « QRARTI »

_COLONNES = (
    "a.id, a.adresse, a.titre, a.resume, a.auteur, a.texte, a.texte_html, a.alt, a.video, a.publie_le, a.retire, "
    "a.version, "
    "(SELECT f.id FROM articles_fichiers f WHERE f.article_id = a.id AND f.genre = 'image'), "
    "(SELECT f.id FROM articles_fichiers f WHERE f.article_id = a.id AND f.genre = 'pdf'), "
    "ARRAY(SELECT i.id::text FROM articles_images i WHERE i.article_id = a.id)"
)
_SORTIS = "a.publie_le IS NOT NULL AND a.publie_le <= %s AND NOT a.retire"
_ORDRE_PUBLIC = "ORDER BY a.publie_le DESC, a.id"


def _article(ligne: tuple) -> Article:
    (identifiant, adresse, titre, resume, auteur, ancien, texte, alt, video, publie_le, retire, version,
     image, pdf, images) = ligne
    return Article(
        identifiant=str(identifiant),
        contenu=Contenu(titre=titre, adresse=adresse or "", resume=resume, auteur=auteur,
                        # NULL : écrit par l'ancienne version du service depuis le démarrage de celle-ci.
                        texte=convertis(ancien) if texte is None else texte, alt=alt, video=video),
        publie_le=publie_le, retire=retire, version=version,
        image=str(image) if image else None, pdf=str(pdf) if pdf else None, images=frozenset(images),
    )


def _cle(identifiant: str) -> uuid.UUID:
    try:
        return uuid.UUID(identifiant)
    except ValueError:
        raise ArticleIntrouvable(identifiant) from None


class DepotArticlesPostgres:
    def __init__(self, base: Base, total_max: int = TOTAL_MAX) -> None:
        self._base = base
        self._total_max = total_max

    # --- articles --------------------------------------------------------------

    @staticmethod
    def _relis(cnx: psycopg.Connection, cle: uuid.UUID) -> Article:
        ligne = cnx.execute(f"SELECT {_COLONNES} FROM articles a WHERE a.id = %s", (cle,)).fetchone()
        assert ligne is not None
        return _article(ligne)

    @staticmethod
    def _echec_d_ecriture(cnx: psycopg.Connection, cle: uuid.UUID) -> Exception:
        """Une écriture sous version n'a touché aucune ligne : l'article manque, ou a changé."""
        existe = cnx.execute("SELECT 1 FROM articles WHERE id = %s", (cle,)).fetchone()
        return ConflitDeVersion(str(cle)) if existe else ArticleIntrouvable(str(cle))

    def cree(self, contenu: Contenu) -> Article:
        with self._base.connexion() as cnx:
            try:
                with cnx.transaction():
                    ligne = cnx.execute(
                        "INSERT INTO articles (adresse, titre, resume, auteur, texte_html, alt, video) "
                        "VALUES (%s, %s, %s, %s, %s, %s, %s) RETURNING id",
                        (contenu.adresse or None, contenu.titre, contenu.resume, contenu.auteur,
                         contenu.texte, contenu.alt, contenu.video),
                    ).fetchone()
            except UniqueViolation:
                raise AdresseDejaPrise(contenu.adresse) from None
            assert ligne is not None
            return self._relis(cnx, ligne[0])

    def lis(self, identifiant: str) -> Article | None:
        try:
            cle = uuid.UUID(identifiant)
        except ValueError:
            return None
        with self._base.connexion() as cnx:
            ligne = cnx.execute(f"SELECT {_COLONNES} FROM articles a WHERE a.id = %s", (cle,)).fetchone()
        return _article(ligne) if ligne else None

    def liste(self) -> list[Article]:
        # Les brouillons d'abord, puis du plus récemment publié au plus ancien.
        with self._base.connexion() as cnx:
            lignes = cnx.execute(
                f"SELECT {_COLONNES} FROM articles a ORDER BY a.publie_le DESC NULLS FIRST, a.id"
            ).fetchall()
        return [_article(ligne) for ligne in lignes]

    def ecrit(self, article: Article, version: int) -> Article:
        cle = _cle(article.identifiant)
        c = article.contenu
        with self._base.connexion() as cnx:
            try:
                with cnx.transaction():
                    self._note_les_images_citees(cnx, cle, c.texte)
                    touchees = cnx.execute(
                        "UPDATE articles SET adresse = %s, titre = %s, resume = %s, auteur = %s, "
                        "texte_html = %s, alt = %s, video = %s, publie_le = %s, retire = %s, "
                        "version = version + 1 WHERE id = %s AND version = %s",
                        (c.adresse or None, c.titre, c.resume, c.auteur, c.texte, c.alt, c.video,
                         article.publie_le, article.retire, cle, version),
                    ).rowcount
            except UniqueViolation:
                raise AdresseDejaPrise(c.adresse) from None
            if touchees != 1:
                raise self._echec_d_ecriture(cnx, cle)
            self._efface_les_images_oubliees(cnx, cle)
            return self._relis(cnx, cle)

    def supprime(self, identifiant: str, version: int, maintenant: datetime) -> None:
        cle = _cle(identifiant)
        with self._base.connexion() as cnx:
            # La date est testée dans le DELETE lui-même : un article dont la date vient
            # de passer n'est plus effaçable, même si l'appelant l'a vu programmé.
            effaces = cnx.execute(
                "DELETE FROM articles WHERE id = %s AND version = %s "
                "AND (publie_le IS NULL OR publie_le > %s)", (cle, version, maintenant)
            ).rowcount
            if effaces == 1:
                return
            ligne = cnx.execute("SELECT publie_le FROM articles WHERE id = %s", (cle,)).fetchone()
            if ligne is None:
                raise ArticleIntrouvable(identifiant)
            if ligne[0] is not None and ligne[0] <= maintenant:
                raise ArticleInvalide(REFUS_SUPPRESSION)
            raise ConflitDeVersion(identifiant)

    # --- fichiers --------------------------------------------------------------

    @staticmethod
    def _note_les_images_citees(cnx: psycopg.Connection, cle: uuid.UUID, texte: str) -> None:
        """Date les images que citait le texte remplacé ou que cite le nouveau : leur délai repart."""
        cnx.execute("SELECT 1 FROM articles WHERE id = %s FOR UPDATE", (cle,))
        cnx.execute(
            "UPDATE articles_images i SET citee_le = now() FROM articles a WHERE a.id = i.article_id AND a.id = %s "
            "AND (position(i.id::text in a.texte_html) > 0 OR position(i.id::text in %s) > 0)", (cle, texte))

    @staticmethod
    def _efface_les_images_oubliees(cnx: psycopg.Connection, cle: uuid.UUID) -> None:
        """Un jour de délai : une saisie refusée, rendue à copier, retrouve encore ses images."""
        cnx.execute(
            "DELETE FROM articles_images i USING articles a WHERE a.id = i.article_id AND a.id = %s "
            "AND position(i.id::text in a.texte_html) = 0 AND i.citee_le < now() - interval '1 day'", (cle,))

    @staticmethod
    def _place_prise(cnx: psycopg.Connection) -> int:
        ligne = cnx.execute("SELECT (SELECT COALESCE(SUM(taille), 0) FROM articles_fichiers) "
                            "+ (SELECT COALESCE(SUM(taille), 0) FROM articles_images)").fetchone()
        assert ligne is not None
        return int(ligne[0])

    def depose_image(self, identifiant: str, type_mime: str, octets: bytes) -> str:
        cle = _cle(identifiant)
        with self._base.connexion() as cnx:
            cnx.execute("SELECT pg_advisory_xact_lock(%s)", (CLE_VERROU,))
            if cnx.execute("SELECT 1 FROM articles WHERE id = %s FOR UPDATE", (cle,)).fetchone() is None:
                raise ArticleIntrouvable(identifiant)
            self._efface_les_images_oubliees(cnx, cle)
            deposees = cnx.execute("SELECT count(*) FROM articles_images WHERE article_id = %s", (cle,)).fetchone()
            assert deposees is not None
            if deposees[0] >= IMAGES_DEPOSEES_MAX:
                raise ArticleInvalide(REFUS_IMAGES)
            if self._place_prise(cnx) + len(octets) > self._total_max:
                raise PlaceEpuisee()
            ligne = cnx.execute("INSERT INTO articles_images (article_id, type_mime, octets, taille) "
                                "VALUES (%s, %s, %s, %s) RETURNING id",
                                (cle, type_mime, octets, len(octets))).fetchone()
            assert ligne is not None
            return str(ligne[0])

    def depose(self, identifiant: str, version: int, genre: str, type_mime: str, octets: bytes) -> Article:
        cle = _cle(identifiant)
        with self._base.connexion() as cnx:
            # Le verrou d'abord, le total ensuite : il tient jusqu'à la validation, donc
            # le dépôt suivant voit celui-ci. Toujours pris avant le verrou de ligne,
            # dans le même ordre pour tous : pas d'interblocage.
            cnx.execute("SELECT pg_advisory_xact_lock(%s)", (CLE_VERROU,))
            touchees = cnx.execute(
                "UPDATE articles SET version = version + 1 WHERE id = %s AND version = %s", (cle, version)
            ).rowcount
            if touchees != 1:
                raise self._echec_d_ecriture(cnx, cle)
            # L'ancien fichier du même genre est remplacé : il ne compte pas.
            cnx.execute("DELETE FROM articles_fichiers WHERE article_id = %s AND genre = %s", (cle, genre))
            if self._place_prise(cnx) + len(octets) > self._total_max:
                raise PlaceEpuisee()  # la transaction est annulée : l'ancien fichier reste
            cnx.execute(
                "INSERT INTO articles_fichiers (article_id, genre, type_mime, octets, taille) "
                "VALUES (%s, %s, %s, %s, %s)", (cle, genre, type_mime, octets, len(octets))
            )
            return self._relis(cnx, cle)

    def enleve(self, identifiant: str, genre: str) -> Article:
        cle = _cle(identifiant)
        with self._base.connexion() as cnx:
            if cnx.execute("SELECT 1 FROM articles WHERE id = %s FOR UPDATE", (cle,)).fetchone() is None:
                raise ArticleIntrouvable(identifiant)
            retires = cnx.execute(
                "DELETE FROM articles_fichiers WHERE article_id = %s AND genre = %s", (cle, genre)
            ).rowcount
            if retires:
                cnx.execute("UPDATE articles SET version = version + 1 WHERE id = %s", (cle,))
            return self._relis(cnx, cle)

    def _fichier(self, ligne: tuple | None, table: str = "articles_fichiers") -> Fichier | None:
        if ligne is None:
            return None
        identifiant, type_mime, taille, adresse = ligne
        return Fichier(identifiant=str(identifiant), type_mime=type_mime, taille=taille,
                       nom=nom_du_fichier(adresse or "", type_mime),
                       morceaux=lambda: self._morceaux(table, identifiant, taille))

    def _morceaux(self, table: str, identifiant: uuid.UUID, taille: int) -> Iterator[bytes]:
        debut = 1  # substring() compte depuis 1
        while debut <= taille:
            # Une connexion par tranche : entre deux lectures du client, aucune transaction ne reste ouverte.
            with self._base.connexion() as cnx:
                ligne = cnx.execute(
                    f"SELECT substring(octets from %s::int for %s::int) FROM {table} WHERE id = %s",
                    # En binaire : en texte, la base enverrait chaque octet sur deux caractères à redécoder.
                    (debut, MORCEAU, identifiant), binary=True,
                ).fetchone()
            if ligne is None:
                raise DepotIndisponible("fichier disparu pendant la lecture")
            yield bytes(ligne[0])
            debut += MORCEAU

    def fichier_admin(self, identifiant: str, genre: str) -> Fichier | None:
        try:
            cle = uuid.UUID(identifiant)
        except ValueError:
            return None
        with self._base.connexion() as cnx:
            ligne = cnx.execute(
                "SELECT f.id, f.type_mime, f.taille, a.adresse FROM articles_fichiers f "
                "JOIN articles a ON a.id = f.article_id WHERE a.id = %s AND f.genre = %s", (cle, genre)
            ).fetchone()
        return self._fichier(ligne)

    def fichier_public(self, identifiant: str, maintenant: datetime) -> Fichier | None:
        try:
            cle = uuid.UUID(identifiant)
        except ValueError:
            return None
        with self._base.connexion() as cnx:
            ligne = cnx.execute(
                "SELECT f.id, f.type_mime, f.taille, a.adresse FROM articles_fichiers f "
                f"JOIN articles a ON a.id = f.article_id WHERE f.id = %s AND {_SORTIS}", (cle, maintenant)
            ).fetchone()
            if ligne is not None:
                return self._fichier(ligne)
            # Envoyée sans être enregistrée, ou retirée du texte : le public ne la voit pas.
            image = cnx.execute(
                "SELECT i.id, i.type_mime, i.taille, a.adresse FROM articles_images i "
                f"JOIN articles a ON a.id = i.article_id WHERE i.id = %s AND {_SORTIS} "
                "AND position(i.id::text in a.texte_html) > 0", (cle, maintenant)
            ).fetchone()
        return self._fichier(image, "articles_images")

    def image_admin(self, identifiant: str, image: str) -> Fichier | None:
        try:
            cles = (uuid.UUID(identifiant), uuid.UUID(image))
        except ValueError:
            return None
        with self._base.connexion() as cnx:
            ligne = cnx.execute(
                "SELECT i.id, i.type_mime, i.taille, a.adresse FROM articles_images i "
                "JOIN articles a ON a.id = i.article_id WHERE a.id = %s AND i.id = %s", cles
            ).fetchone()
        return self._fichier(ligne, "articles_images")

    # --- le public -------------------------------------------------------------

    def public(self, adresse: str, maintenant: datetime) -> Article | None:
        if not adresse:
            return None
        with self._base.connexion() as cnx:
            ligne = cnx.execute(
                f"SELECT {_COLONNES} FROM articles a WHERE a.adresse = %s AND {_SORTIS}", (adresse, maintenant)
            ).fetchone()
        return _article(ligne) if ligne else None

    def publics(self, maintenant: datetime, page: int) -> tuple[list[Article], int]:
        with self._base.connexion() as cnx:
            total = cnx.execute(f"SELECT count(*) FROM articles a WHERE {_SORTIS}", (maintenant,)).fetchone()
            assert total is not None
            pages = max(1, -(-total[0] // PAR_PAGE))
            if page < 1 or page > pages:
                return [], pages
            lignes = cnx.execute(
                f"SELECT {_COLONNES} FROM articles a WHERE {_SORTIS} {_ORDRE_PUBLIC} LIMIT %s OFFSET %s",
                (maintenant, PAR_PAGE, (page - 1) * PAR_PAGE),
            ).fetchall()
        return [_article(ligne) for ligne in lignes], pages

    def tous_publics(self, maintenant: datetime) -> list[Article]:
        with self._base.connexion() as cnx:
            lignes = cnx.execute(
                f"SELECT {_COLONNES} FROM articles a WHERE {_SORTIS} {_ORDRE_PUBLIC}", (maintenant,)
            ).fetchall()
        return [_article(ligne) for ligne in lignes]

    def dernier_public(self, maintenant: datetime) -> Article | None:
        with self._base.connexion() as cnx:
            ligne = cnx.execute(
                f"SELECT {_COLONNES} FROM articles a WHERE {_SORTIS} {_ORDRE_PUBLIC} LIMIT 1", (maintenant,)
            ).fetchone()
        return _article(ligne) if ligne else None
