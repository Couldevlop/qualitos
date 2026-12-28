"""Le passage des articles de l'ancienne syntaxe au texte mis en forme (ADR 0180).

L'ancien texte n'est jamais modifié ni effacé : sa conversion se range à côté. Un
article déjà converti n'est plus touché, la migration se rejoue donc sans effet.
"""

from __future__ import annotations

import psycopg

from .assainissement import assainis
from .texte import rendu


def convertis(ancien: str) -> str:
    return assainis(rendu(ancien))


def convertis_les_articles(cnx: psycopg.Connection) -> None:
    lignes = cnx.execute("SELECT id, texte FROM articles WHERE texte_html IS NULL FOR UPDATE").fetchall()
    for identifiant, ancien in lignes:
        # La version avance : une page ouverte avant la conversion ne peut plus l'écraser.
        cnx.execute("UPDATE articles SET texte_html = %s, version = version + 1 WHERE id = %s",
                    (convertis(ancien), identifiant))
