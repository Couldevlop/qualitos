"""Le type d'un fichier déposé, lu à ses premiers octets.

Ni le nom du fichier ni le type annoncé par le navigateur ne comptent : ils
viennent de celui qui dépose. Les formats admis sont une liste blanche étroite ;
SVG, HTML et GIF n'y figurent pas, un SVG pouvant porter du script.
"""

from __future__ import annotations

MIO = 1024 * 1024

TAILLE_MAX = {"image": 2 * MIO, "pdf": 10 * MIO}

# Le total de tous les fichiers conservés : la base du site est petite et sauvegardée en entier.
TOTAL_MAX = 200 * MIO

# Une lecture rend le fichier par tranches de cette taille, pour ne jamais le charger d'un bloc.
MORCEAU = 256 * 1024

# (signature au premier octet, type renvoyé), par genre.
_SIGNATURES = {
    "image": (
        (b"\x89PNG\r\n\x1a\n", "image/png"),
        (b"\xff\xd8\xff", "image/jpeg"),
    ),
    "pdf": ((b"%PDF-", "application/pdf"),),
}

_LIBELLES = {"image": "L'image", "pdf": "Le PDF"}
_FORMATS = {"image": "PNG ou JPEG", "pdf": "PDF"}


class FichierRefuse(ValueError):
    """Le fichier est vide, trop gros ou d'un format non admis."""


def type_du_fichier(octets: bytes, genre: str) -> str:
    """Rend le type du fichier, ou lève `FichierRefuse` avec un motif lisible."""
    if genre not in _SIGNATURES:
        raise ValueError(f"genre de fichier inconnu : {genre!r}")
    libelle = _LIBELLES[genre]
    if not octets:
        raise FichierRefuse(f"{libelle} est vide.")
    if len(octets) > TAILLE_MAX[genre]:
        raise FichierRefuse(f"{libelle} dépasse {TAILLE_MAX[genre] // MIO} Mio.")
    for signature, type_mime in _SIGNATURES[genre]:
        if octets.startswith(signature):
            return type_mime
    raise FichierRefuse(f"{libelle} doit être au format {_FORMATS[genre]}.")
