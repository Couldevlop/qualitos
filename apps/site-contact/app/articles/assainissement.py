"""L'assainissement du texte par nh3 : seul ce que nomme la liste blanche en sort.

Le HTML reçu est relu par un analyseur de navigateur puis réécrit. Rien n'est
recherché « de dangereux » : une balise, un attribut ou une classe qui n'est pas
dans le vocabulaire (`texte_riche`) disparaît, son texte reste.
"""

from __future__ import annotations

import re

import nh3

from .texte_riche import ADRESSE_IMAGES, ATTRIBUTS, BALISES, CLASSES, adresse_admise

# Une image s'affiche dans l'administration sous une autre adresse que chez le public :
# seul l'identifiant final compte, l'adresse enregistrée est toujours la publique.
_IMAGE = re.compile(r"/(?:[a-z0-9-]+/)+([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})")
_NOMBRE = re.compile(r"[1-9][0-9]{0,2}")
FUSION_MAX = 20


def _attribut(balise: str, nom: str, valeur: str) -> str | None:
    if nom == "href":
        return valeur if adresse_admise(valeur) else None
    if nom == "src":
        image = _IMAGE.fullmatch(valeur)
        return f"{ADRESSE_IMAGES}{image.group(1)}" if image else None
    if nom in ("colspan", "rowspan", "start"):
        admis = _NOMBRE.fullmatch(valeur) and (nom == "start" or int(valeur) <= FUSION_MAX)
        return valeur if admis else None
    return valeur


_NETTOYEUR = nh3.Cleaner(
    tags=set(BALISES),
    clean_content_tags={"script", "style", "title", "template", "noscript", "iframe", "svg", "math"},
    attributes={balise: set(noms) for balise, noms in ATTRIBUTS.items()},
    allowed_classes={balise: set(noms) for balise, noms in CLASSES.items()},
    attribute_filter=_attribut,
    url_schemes={"https"},
    link_rel="noopener noreferrer",
)


def assainis(html: str) -> str:
    return _NETTOYEUR.clean(html)
