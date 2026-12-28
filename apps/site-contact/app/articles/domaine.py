"""Le métier des articles du site : ce qu'ils contiennent, leur cycle de vie, leurs dates.

Aucune dépendance au web ni à la base. Quatre états, déduits de la date de
publication, du retrait et de l'instant donné :

- brouillon : pas de date de publication ;
- programmé : date dans le futur ;
- publié : date atteinte, article non retiré ;
- retiré : retiré après avoir été publié.

L'horloge entre toujours en paramètre (`maintenant`). Le domaine ne touche pas à
`version` : c'est le dépôt qui l'incrémente à l'écriture.
"""

from __future__ import annotations

import enum
import re
import unicodedata
from dataclasses import dataclass, replace
from datetime import datetime, timezone
from typing import Callable, Iterator, Protocol
from urllib.parse import urlsplit
from zoneinfo import ZoneInfo

from .texte_riche import lis

AUTEURS = ("Dr. Ahmed EL MOUATASSIM", "Waopron COULIBALY")

PARIS = ZoneInfo("Europe/Paris")

# Pour le texte, la limite porte sur les caractères lus, pas sur les balises.
LIMITES = {"titre": 120, "adresse": 80, "resume": 200, "texte": 30_000, "alt": 200, "video": 500}

HTML_MAX = 200_000
IMAGES_MAX = 10

# Les réseaux dont un lien vidéo peut être repris ; le domaine lui-même ou l'un de ses sous-domaines.
HOTES_VIDEO = ("linkedin.com", "facebook.com", "instagram.com", "tiktok.com", "youtube.com", "youtu.be")

_ADRESSE = re.compile(r"[a-z0-9]+(-[a-z0-9]+)*")
_HOTE = re.compile(r"[a-z0-9-]+(\.[a-z0-9-]+)+")
_SAISIE = re.compile(r"\d{4}-\d{2}-\d{2}T\d{2}:\d{2}")

_MOIS = (
    "janvier", "février", "mars", "avril", "mai", "juin",
    "juillet", "août", "septembre", "octobre", "novembre", "décembre",
)

# Lettres latines qui ne se décomposent pas en lettre + accent.
_LIGATURES = str.maketrans({"œ": "oe", "æ": "ae", "ß": "ss"})


class Etat(str, enum.Enum):
    BROUILLON = "brouillon"
    PROGRAMME = "programme"
    PUBLIE = "publie"
    RETIRE = "retire"


class ArticleInvalide(ValueError):
    """Refus d'une modification ou d'une transition ; `erreurs` associe un champ à son message.

    Un refus de transition porte le champ `etat`.
    """

    def __init__(self, erreurs: dict[str, str] | str):
        if isinstance(erreurs, str):
            erreurs = {"etat": erreurs}
        self.erreurs = erreurs
        super().__init__(" ".join(erreurs.values()))


@dataclass(frozen=True)
class Contenu:
    titre: str
    adresse: str
    resume: str
    auteur: str
    texte: str
    alt: str
    video: str


def _video_admise(lien: str) -> bool:
    # Un navigateur lit « \\ » comme « / » : urlsplit, non. Sans ce refus,
    # https://autre.fr\\.youtube.com passerait pour un hôte youtube.
    if any(c.isspace() or c == "\\" or ord(c) < 32 or ord(c) == 127 for c in lien):
        return False
    try:
        parties = urlsplit(lien)
        port = parties.port
    except ValueError:
        return False
    hote = parties.hostname or ""
    if not _HOTE.fullmatch(hote):
        return False
    return (
        parties.scheme == "https"
        and parties.username is None and parties.password is None
        and port in (None, 443)
        and any(hote == h or hote.endswith("." + h) for h in HOTES_VIDEO)
    )


def _erreurs_de_format(c: Contenu) -> dict[str, str]:
    """Bornes et formats : valent pour un brouillon comme pour un article publié."""
    erreurs: dict[str, str] = {}
    noms = {
        "titre": "Le titre", "adresse": "L'adresse", "resume": "Le résumé",
        "texte": "Le texte", "alt": "Le texte de remplacement de l'image", "video": "Le lien vidéo",
    }
    texte = lis(c.texte)
    for champ, limite in LIMITES.items():
        valeur = texte.visible if champ == "texte" else getattr(c, champ)
        if len(valeur) > limite:
            erreurs[champ] = f"{noms[champ]} dépasse {limite:,} caractères.".replace(",", " ")
    if len(texte.images) > IMAGES_MAX:
        erreurs["texte"] = f"Le texte contient plus de {IMAGES_MAX} images."
    if len(c.texte) > HTML_MAX:
        erreurs["texte"] = "La mise en forme du texte est trop lourde : simplifiez les tableaux et les couleurs."
    if c.adresse and "adresse" not in erreurs and not _ADRESSE.fullmatch(c.adresse):
        erreurs["adresse"] = "L'adresse ne contient que des minuscules, des chiffres et des tirets isolés."
    if c.auteur and c.auteur not in AUTEURS:
        erreurs["auteur"] = "Cet auteur n'est pas dans la liste."
    if c.video and "video" not in erreurs and not _video_admise(c.video):
        erreurs["video"] = (
            "Le lien vidéo doit commencer par https:// et venir de LinkedIn, Facebook, "
            "Instagram, TikTok ou YouTube."
        )
    return erreurs


def _erreurs_de_completude(c: Contenu, a_une_image: bool) -> dict[str, str]:
    """Ce qu'il faut pour qu'un article puisse être vu du public."""
    exigences = {
        "titre": "Le titre est obligatoire.", "adresse": "L'adresse est obligatoire.",
        "resume": "Le résumé est obligatoire.", "auteur": "L'auteur est obligatoire.",
        "texte": "Le texte est obligatoire.",
    }
    texte = lis(c.texte)
    valeurs = {champ: getattr(c, champ) for champ in exigences} | {"texte": texte.visible}
    erreurs = {champ: message for champ, message in exigences.items() if not valeurs[champ].strip()}
    if any(not image.alt.strip() for image in texte.images):
        erreurs.setdefault("texte", "Chaque image du texte demande un texte de remplacement : ce qu'elle montre.")
    if a_une_image and not c.alt.strip():
        erreurs["alt"] = "Le texte de remplacement de l'image est obligatoire."
    return erreurs


def _leve(*lots: dict[str, str]) -> None:
    """Fusionne les lots d'erreurs (le premier message d'un champ l'emporte) et lève s'il en reste."""
    fusion: dict[str, str] = {}
    for lot in lots:
        for champ, message in lot.items():
            fusion.setdefault(champ, message)
    if fusion:
        raise ArticleInvalide(fusion)


@dataclass(frozen=True)
class Article:
    identifiant: str
    contenu: Contenu
    publie_le: datetime | None
    retire: bool
    version: int
    image: str | None
    pdf: str | None
    # Les images déposées pour le texte, citées ou non.
    images: frozenset[str] = frozenset()

    def etat(self, maintenant: datetime) -> Etat:
        if self.publie_le is None:
            return Etat.BROUILLON
        if self.publie_le > maintenant:
            return Etat.PROGRAMME
        return Etat.RETIRE if self.retire else Etat.PUBLIE

    def _est_sorti(self, maintenant: datetime) -> bool:
        return self.publie_le is not None and self.publie_le <= maintenant

    def modifie(self, contenu: Contenu, maintenant: datetime) -> Article:
        refus: dict[str, str] = {}
        if self._est_sorti(maintenant) and contenu.adresse != self.contenu.adresse:
            refus["adresse"] = "L'adresse ne change plus une fois l'article sorti."
        if not {image.identifiant for image in lis(contenu.texte).images} <= self.images:
            refus["texte"] = ("Une image du texte n'appartient pas à cet article : enlevez-la, "
                              "puis ajoutez-la avec le bouton Image.")
        complet: dict[str, str] = {}
        if self.etat(maintenant) in (Etat.PROGRAMME, Etat.PUBLIE):
            complet = _erreurs_de_completude(contenu, self.image is not None)
        _leve(refus, _erreurs_de_format(contenu), complet)
        return replace(self, contenu=contenu)

    def publie(self, quand: datetime, maintenant: datetime) -> Article:
        if self.etat(maintenant) not in (Etat.BROUILLON, Etat.PROGRAMME):
            raise ArticleInvalide("Seul un brouillon ou un article programmé peut être publié ou reprogrammé.")
        date: dict[str, str] = {}
        if quand < maintenant:
            date["publie_le"] = "La date de publication ne peut pas être dans le passé."
        _leve(
            date, _erreurs_de_format(self.contenu),
            _erreurs_de_completude(self.contenu, self.image is not None),
        )
        return replace(self, publie_le=quand)

    def deprogramme(self, maintenant: datetime) -> Article:
        if self.etat(maintenant) is not Etat.PROGRAMME:
            raise ArticleInvalide("Seul un article programmé peut être déprogrammé.")
        return replace(self, publie_le=None)

    def retire_du_site(self, maintenant: datetime) -> Article:
        if self.etat(maintenant) is not Etat.PUBLIE:
            raise ArticleInvalide("Seul un article publié peut être retiré du site.")
        return replace(self, retire=True)

    def republie(self, maintenant: datetime) -> Article:
        if self.etat(maintenant) is not Etat.RETIRE:
            raise ArticleInvalide("Seul un article retiré peut être republié.")
        _leve(_erreurs_de_format(self.contenu), _erreurs_de_completude(self.contenu, self.image is not None))
        return replace(self, retire=False)

    def supprimable(self, maintenant: datetime) -> bool:
        """Un article qui n'est jamais sorti peut disparaître ; ensuite, on le retire seulement."""
        return not self._est_sorti(maintenant)


def adresse_depuis(titre: str) -> str:
    """Propose l'adresse d'un titre : minuscules sans accent, tirets, 80 caractères au plus."""
    bas = titre.lower().translate(_LIGATURES)
    sans_accent = "".join(c for c in unicodedata.normalize("NFKD", bas) if not unicodedata.combining(c))
    adresse = re.sub(r"[^a-z0-9]+", "-", sans_accent).strip("-")
    return adresse[: LIMITES["adresse"]].rstrip("-")


def instant_paris(saisie: str) -> datetime:
    """Lit une saisie `AAAA-MM-JJTHH:MM` à l'heure de Paris et la rend en UTC.

    Une heure qui n'existe pas (passage à l'heure d'été) est refusée ; une heure
    qui existe deux fois (passage à l'heure d'hiver) prend sa première occurrence.
    """
    invalide = ArticleInvalide({"publie_le": "La date de publication n'est pas valide."})
    if not _SAISIE.fullmatch(saisie):
        raise invalide
    try:
        local = datetime.strptime(saisie, "%Y-%m-%dT%H:%M")
    except ValueError:
        raise invalide from None
    try:
        instant = local.replace(tzinfo=PARIS).astimezone(timezone.utc)
        retour = instant.astimezone(PARIS).replace(tzinfo=None)
    except OverflowError:
        # Une année aux confins du calendrier ne tient plus en UTC.
        raise invalide from None
    if retour != local:
        raise ArticleInvalide({"publie_le": "Cette heure n'existe pas à Paris (changement d'heure)."})
    return instant


def saisie_paris(instant: datetime) -> str:
    """L'instant à l'heure de Paris, au format du champ `datetime-local`."""
    return instant.astimezone(PARIS).strftime("%Y-%m-%dT%H:%M")


def jour_paris(instant: datetime) -> str:
    """Le jour à Paris, pour la page publique : « 12 janvier 2027 », « 1er mars 2027 »."""
    local = instant.astimezone(PARIS)
    jour = "1er" if local.day == 1 else str(local.day)
    return f"{jour} {_MOIS[local.month - 1]} {local.year}"


def affiche_paris(instant: datetime) -> str:
    """L'instant à l'heure de Paris, pour l'affichage : « 12 janvier 2027 à 08:30 »."""
    return f"{jour_paris(instant)} à {instant.astimezone(PARIS):%H:%M}"


# --- ce que le dépôt promet ------------------------------------------------------

PAR_PAGE = 12

_EXTENSIONS = {"application/pdf": "pdf", "image/png": "png", "image/jpeg": "jpg"}


# Dix images dans le texte, et autant d'envoyées sans être encore enregistrées.
IMAGES_DEPOSEES_MAX = 2 * IMAGES_MAX
REFUS_IMAGES = ("Trop d'images envoyées pour cet article : enregistrez-le. Celles que le texte ne cite plus "
                "s'effacent au bout d'un jour.")

REFUS_SUPPRESSION = "Un article déjà sorti ne se supprime pas : on le retire du site."


class ConflitDeVersion(RuntimeError):
    """L'article a changé depuis que l'appelant l'a lu."""


class ArticleIntrouvable(LookupError):
    """Aucun article ne porte cet identifiant."""


class AdresseDejaPrise(ValueError):
    """Un autre article a déjà cette adresse."""


class PlaceEpuisee(RuntimeError):
    """Le total des fichiers conservés dépasserait la limite."""


@dataclass(frozen=True)
class Fichier:
    identifiant: str
    type_mime: str
    taille: int
    nom: str
    # Chaque appel rend un nouvel itérateur sur les octets, par tranches de 256 Kio.
    morceaux: Callable[[], Iterator[bytes]]


def nom_du_fichier(adresse: str, type_mime: str) -> str:
    """Le nom proposé au téléchargement : l'adresse de l'article, ou « article » pour un brouillon."""
    return f"{adresse or 'article'}.{_EXTENSIONS[type_mime]}"


class DepotArticles(Protocol):
    """Conservation des articles et de leurs fichiers.

    Toute écriture sur un article vérifie sa version et l'incrémente. Les lectures
    publiques reçoivent l'instant : le dépôt filtre lui-même ce qui est sorti.
    """

    def cree(self, contenu: Contenu) -> Article: ...
    def lis(self, identifiant: str) -> Article | None: ...
    def liste(self) -> list[Article]: ...
    def ecrit(self, article: Article, version: int) -> Article: ...
    def supprime(self, identifiant: str, version: int, maintenant: datetime) -> None: ...
    def depose(self, identifiant: str, version: int, genre: str, type_mime: str, octets: bytes) -> Article: ...
    def depose_image(self, identifiant: str, type_mime: str, octets: bytes) -> str: ...
    def enleve(self, identifiant: str, genre: str) -> Article: ...
    def public(self, adresse: str, maintenant: datetime) -> Article | None: ...
    def publics(self, maintenant: datetime, page: int) -> tuple[list[Article], int]: ...
    def tous_publics(self, maintenant: datetime) -> list[Article]: ...
    def dernier_public(self, maintenant: datetime) -> Article | None: ...
    def fichier_public(self, identifiant: str, maintenant: datetime) -> Fichier | None: ...
    def fichier_admin(self, identifiant: str, genre: str) -> Fichier | None: ...
    def image_admin(self, identifiant: str, image: str) -> Fichier | None: ...
