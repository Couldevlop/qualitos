"""Le texte mis en forme d'un article : ce qu'il peut contenir, et comment on le lit.

Le texte est du HTML restreint à une liste blanche. Couleurs, tailles et
alignements n'y sont jamais des styles : ce sont des classes connues, dont les
valeurs vivent dans la feuille du site (`apps/site/styles.css`).
"""

from __future__ import annotations

from dataclasses import dataclass
from html.parser import HTMLParser

ALIGNEMENTS = frozenset({"aligne-centre", "aligne-droite", "aligne-justifie"})
RETRAITS = frozenset({"retrait-1", "retrait-2", "retrait-3"})
COULEURS = frozenset({"couleur-marine", "couleur-bleu", "couleur-orange"})
FONDS = frozenset({"fond-orange", "fond-bleu"})
TAILLES = frozenset({"taille-petite", "taille-moyenne", "taille-pleine"})
POSITIONS = frozenset({"position-gauche", "position-centre", "position-droite"})

BALISES = frozenset({
    "p", "h2", "h3", "h4", "br", "hr", "blockquote", "ul", "ol", "li",
    "strong", "em", "u", "s", "span", "mark", "a",
    "figure", "img", "figcaption", "table", "tbody", "tr", "th", "td",
})
ATTRIBUTS = {
    "a": frozenset({"href"}), "img": frozenset({"src", "alt"}), "ol": frozenset({"start"}),
    "th": frozenset({"colspan", "rowspan"}), "td": frozenset({"colspan", "rowspan"}),
}
CLASSES = {
    **{bloc: ALIGNEMENTS | RETRAITS for bloc in ("p", "h2", "h3", "h4")},
    "span": COULEURS, "mark": FONDS, "figure": TAILLES | POSITIONS,
}

# Où le public trouve une image d'article ; le texte enregistré ne cite que cette adresse.
ADRESSE_IMAGES = "/articles/fichiers/"


@dataclass(frozen=True)
class ImageCitee:
    identifiant: str
    alt: str


@dataclass(frozen=True)
class Lecture:
    """Ce qu'un lecteur voit du texte : ses caractères, sans les balises, et ses images."""

    visible: str
    images: tuple[ImageCitee, ...]


class _Lecteur(HTMLParser):
    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.morceaux: list[str] = []
        self.images: list[ImageCitee] = []

    def handle_data(self, data: str) -> None:
        self.morceaux.append(data)

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        if tag == "img":
            valeurs = dict(attrs)
            self.images.append(ImageCitee((valeurs.get("src") or "").removeprefix(ADRESSE_IMAGES),
                                          valeurs.get("alt") or ""))


def lis(html: str) -> Lecture:
    lecteur = _Lecteur()
    lecteur.feed(html)
    lecteur.close()
    return Lecture("".join(lecteur.morceaux), tuple(lecteur.images))


def adresse_admise(adresse: str) -> bool:
    """Un lien mène à une adresse https:// ou à un chemin du site (un seul « / » en tête)."""
    if any(c.isspace() or ord(c) < 32 or ord(c) == 127 for c in adresse):
        return False
    if adresse.startswith("https://"):
        return len(adresse) > len("https://")
    return adresse.startswith("/") and not adresse.startswith(("//", "/\\"))
