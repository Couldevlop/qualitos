"""L'éditeur visuel, côté serveur : ses fichiers, et la politique des pages qui le portent.

Les fichiers viennent de `editeur/`, construits dans l'image (voir le Dockerfile).
Ce sont les seuls scripts de l'administration, et ils ne sont autorisés que sur
les pages de rédaction. Sans eux, le champ de texte montre le HTML et reste
utilisable : le service démarre et enregistre comme d'habitude.
"""

from __future__ import annotations

import hashlib
import logging
from pathlib import Path

from fastapi import Response

from ..admin.web import ENTETES

journal = logging.getLogger("site-contact.articles")

DOSSIER = Path(__file__).parent / "statique"
TYPES = {".js": "text/javascript; charset=utf-8", ".css": "text/css; charset=utf-8", ".woff2": "font/woff2"}

# L'ingress `qualitos-site-admin-articles` porte la même : c'est elle que le navigateur reçoit.
CSP_REDACTION = ("default-src 'none'; script-src 'self'; connect-src 'self'; style-src 'self'; font-src 'self'; "
                 "img-src 'self'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'")
CSP_APERCU = CSP_REDACTION.replace("script-src 'self'; connect-src 'self'; ", "")


class Editeur:
    def __init__(self, racine: str, dossier: Path = DOSSIER) -> None:
        self._racine = racine
        self._fichiers = {f.name: f.read_bytes() for f in sorted(dossier.glob("*")) if f.suffix in TYPES}
        if not self._fichiers:
            journal.warning("éditeur visuel absent : la rédaction se fait dans un champ de texte")
        # L'adresse change avec le contenu : le navigateur peut garder ces fichiers sans jamais servir une vieille version.
        self._version = hashlib.sha256(b"".join(self._fichiers.values())).hexdigest()[:12]

    def _adresse(self, nom: str) -> str:
        return f"{self._racine}/{nom}?v={self._version}"

    def styles(self) -> str:
        """Les feuilles du rendu public : celle du site, et ses polices hébergées ici."""
        return ('<link rel="stylesheet" href="/styles.css">'
                f'<link rel="stylesheet" href="{self._adresse("polices.css")}">')

    def tete(self) -> str:
        return (f'{self.styles()}<link rel="stylesheet" href="{self._adresse("editeur.css")}">'
                f'<script type="module" src="{self._adresse("editeur.js")}"></script>')

    def sert(self, nom: str) -> Response | None:
        octets = self._fichiers.get(nom)
        if octets is None:
            return None
        return Response(octets, headers={**ENTETES, "Content-Type": TYPES[Path(nom).suffix],
                                         "Cache-Control": "public, max-age=31536000, immutable"})
