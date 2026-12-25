"""Le rendu du texte d'un article : une syntaxe minimale, sans jamais laisser passer de balise.

Tout est échappé AVANT d'être analysé : la syntaxe ne produit que les balises
écrites ici, et ce qui ne la respecte pas reste affiché tel que saisi (échappé).

Syntaxe : `## ` titre, `- ` élément de liste, `**gras**`, `[libellé](adresse)` avec
une adresse en `https://` ou un chemin du site (un seul `/` en tête).

Le texte peut atteindre 30 000 caractères et vient d'un formulaire : aucune
expression ne peut revenir en arrière sur de longues suites. Les libellés et
adresses de lien sont bornés et excluent les caractères qui les relanceraient,
si bien que chaque position n'est examinée qu'un nombre borné de fois.
"""

from __future__ import annotations

import html
import re

_LIEN = re.compile(r"\[([^\[\]\n]{1,200})\]\(([^()\s]{1,2000})\)")
_GRAS = re.compile(r"\*\*([^*\n]{1,1000})\*\*")


def _adresse_admise(adresse: str) -> bool:
    if any(ord(c) < 32 or ord(c) == 127 for c in adresse):
        return False
    if adresse.startswith("https://"):
        return len(adresse) > len("https://")
    return adresse.startswith("/") and not adresse.startswith(("//", "/\\"))


def _gras(segment: str) -> str:
    return _GRAS.sub(lambda m: f"<strong>{m.group(1)}</strong>", segment)


def _en_ligne(ligne: str) -> str:
    """Liens puis gras, sur une ligne déjà échappée ; le gras vaut aussi dans un libellé."""
    morceaux = []
    debut = 0
    for lien in _LIEN.finditer(ligne):
        morceaux.append(_gras(ligne[debut:lien.start()]))
        libelle, adresse = lien.group(1), lien.group(2)
        if _adresse_admise(adresse):
            externe = ' rel="noopener noreferrer"' if adresse.startswith("https://") else ""
            morceaux.append(f'<a href="{adresse}"{externe}>{_gras(libelle)}</a>')
        else:
            morceaux.append(_gras(lien.group(0)))
        debut = lien.end()
    morceaux.append(_gras(ligne[debut:]))
    return "".join(morceaux)


def rendu(texte: str) -> str:
    """Rend le texte en HTML sûr : titres, paragraphes, listes, gras et liens."""
    echappe = html.escape(texte.replace("\r\n", "\n").replace("\r", "\n"), quote=True)
    sortie: list[str] = []
    paragraphe: list[str] = []
    liste: list[str] = []

    def ferme() -> None:
        if paragraphe:
            sortie.append("<p>" + "<br>\n".join(paragraphe) + "</p>")
            paragraphe.clear()
        if liste:
            sortie.append("<ul>\n" + "\n".join(f"<li>{item}</li>" for item in liste) + "\n</ul>")
            liste.clear()

    for brute in echappe.split("\n"):
        ligne = brute.strip()
        if not ligne:
            ferme()
        elif ligne.startswith("## ") and ligne[3:].strip():
            ferme()
            sortie.append(f"<h2>{_en_ligne(ligne[3:].strip())}</h2>")
        elif ligne.startswith("- ") and ligne[2:].strip():
            if paragraphe:
                ferme()
            liste.append(_en_ligne(ligne[2:].strip()))
        else:
            if liste:
                ferme()
            paragraphe.append(_en_ligne(ligne))
    ferme()
    return "\n".join(sortie)
