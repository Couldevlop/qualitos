"""Le dépôt PostgreSQL des demandes de devis.

Requêtes paramétrées uniquement : aucune valeur reçue n'est jamais concaténée
dans le texte SQL. Les réponses sont stockées en JSON sous leurs CLÉS (pas leurs
intitulés) : renommer un intitulé sur la page ne réécrit pas l'historique.
"""

from __future__ import annotations

import uuid
from datetime import datetime

from psycopg import sql
from psycopg.types.json import Jsonb

from ..base import Base
from .domaine import DemandeDevis, Dossier, Filtre, IssueAlerte


def _dossier(ligne: tuple) -> Dossier:
    identifiant, recue_le, statut, note, reponses, alerte_etat, alerte_le, alerte_raison = ligne
    return Dossier(identifiant=str(identifiant), recue_le=recue_le, statut=statut,
                   note=note, demande=DemandeDevis.relue(reponses),
                   alerte=IssueAlerte.relue(alerte_etat, alerte_le, alerte_raison))


class DepotDevisPostgres:
    def __init__(self, base: Base) -> None:
        self._base = base

    def enregistre(self, demande: DemandeDevis, recue_le: datetime) -> str:
        with self._base.connexion() as cnx:
            ligne = cnx.execute(
                "INSERT INTO demandes_devis (recue_le, offre, reponses) VALUES (%s, %s, %s) "
                "RETURNING id",
                (recue_le, demande.offre, Jsonb(demande.en_dict())),
            ).fetchone()
        assert ligne is not None
        return str(ligne[0])

    def liste(self, filtre: Filtre, limite: int) -> list[Dossier]:
        # Composition par psycopg.sql : les colonnes sont des identifiants du
        # code, les valeurs passent toutes en paramètres.
        conditions: list[sql.Composable] = []
        parametres: list[object] = []
        for colonne, operateur, valeur in (
            ("statut", "=", filtre.statut or None),
            ("offre", "=", filtre.offre or None),
            ("recue_le", ">=", filtre.du),
            ("recue_le", "<", filtre.au),
        ):
            if valeur is not None:
                conditions.append(sql.SQL("{} {} %s").format(sql.Identifier(colonne), sql.SQL(operateur)))
                parametres.append(valeur)
        requete = sql.SQL("SELECT id, recue_le, statut, note, reponses, alerte_etat, alerte_le, "
                          "alerte_raison FROM demandes_devis")
        if conditions:
            requete = requete + sql.SQL(" WHERE ") + sql.SQL(" AND ").join(conditions)
        requete = requete + sql.SQL(" ORDER BY recue_le DESC LIMIT %s")
        parametres.append(limite)
        with self._base.connexion() as cnx:
            lignes = cnx.execute(requete, parametres).fetchall()
        return [_dossier(ligne) for ligne in lignes]

    def lis(self, identifiant: str) -> Dossier | None:
        try:
            cle = uuid.UUID(identifiant)
        except ValueError:
            return None
        with self._base.connexion() as cnx:
            ligne = cnx.execute(
                "SELECT id, recue_le, statut, note, reponses, alerte_etat, alerte_le, alerte_raison "
                "FROM demandes_devis WHERE id = %s",
                (cle,),
            ).fetchone()
        return _dossier(ligne) if ligne else None

    def suit(self, identifiant: str, statut: str, note: str, le: datetime) -> bool:
        try:
            cle = uuid.UUID(identifiant)
        except ValueError:
            return False
        with self._base.connexion() as cnx:
            curseur = cnx.execute(
                "UPDATE demandes_devis SET statut = %s, note = %s, maj_le = %s WHERE id = %s",
                (statut, note, le, cle),
            )
            return curseur.rowcount == 1

    def note_alerte(self, identifiant: str, issue: IssueAlerte) -> None:
        # maj_le n'est pas touché : il date le suivi de l'équipe, pas l'envoi.
        with self._base.connexion() as cnx:
            cnx.execute(
                "UPDATE demandes_devis SET alerte_etat = %s, alerte_le = %s, alerte_raison = %s "
                "WHERE id = %s",
                (issue.etat, issue.le, issue.raison, uuid.UUID(identifiant)),
            )

    def purge(self, avant: datetime) -> int:
        with self._base.connexion() as cnx:
            return cnx.execute("DELETE FROM demandes_devis WHERE recue_le < %s", (avant,)).rowcount
