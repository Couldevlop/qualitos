"""La base PostgreSQL du site : demandes de devis et sécurité de l'administration.

Le formulaire de démonstration n'en dépend PAS : il fonctionnait sans base et
doit continuer de fonctionner si elle tombe. C'est pourquoi la connexion est
ouverte à la demande, jamais au démarrage, et pourquoi l'absence de
configuration désactive le devis et l'administration au lieu d'empêcher le
service de démarrer.

Une connexion par opération : le site reçoit quelques demandes par jour, un
groupe de connexions ne protégerait de rien et garderait des sockets ouverts.
"""

from __future__ import annotations

import os
import threading
from contextlib import contextmanager
from dataclasses import dataclass
from typing import Iterator

import psycopg

from .articles.conversion import convertis_les_articles
from .erreurs import DepotIndisponible

SCHEMA = """
CREATE TABLE IF NOT EXISTS demandes_devis (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    recue_le    timestamptz NOT NULL,
    statut      text NOT NULL DEFAULT 'nouveau',
    note        text NOT NULL DEFAULT '',
    maj_le      timestamptz,
    offre       text NOT NULL,
    reponses    jsonb NOT NULL
);
CREATE INDEX IF NOT EXISTS demandes_devis_recue_le ON demandes_devis (recue_le DESC);
-- L'issue du courriel d'alerte. Ajoutée après coup : ALTER, et non une colonne
-- du CREATE, pour qu'une table existante la reçoive aussi. NULL = inconnue, ce
-- qui est le cas de toute demande antérieure.
ALTER TABLE demandes_devis
    ADD COLUMN IF NOT EXISTS alerte_etat   text,
    ADD COLUMN IF NOT EXISTS alerte_le     timestamptz,
    ADD COLUMN IF NOT EXISTS alerte_raison text;

CREATE TABLE IF NOT EXISTS admin_otp (
    id          smallint PRIMARY KEY CHECK (id = 1),
    dernier_pas bigint NOT NULL
);

-- Un dernier pas par compte. `admin_otp` reste en place : elle n'est plus lue
-- que pour reprendre le pas du compte admin au premier démarrage.
CREATE TABLE IF NOT EXISTS admin_otp_comptes (
    compte      text PRIMARY KEY,
    dernier_pas bigint NOT NULL
);

CREATE TABLE IF NOT EXISTS admin_echecs (
    cle         text NOT NULL,
    instant     timestamptz NOT NULL
);
CREATE INDEX IF NOT EXISTS admin_echecs_cle ON admin_echecs (cle, instant);

CREATE TABLE IF NOT EXISTS admin_journal (
    id          bigserial PRIMARY KEY,
    instant     timestamptz NOT NULL,
    evenement   text NOT NULL,
    resultat    text NOT NULL,
    adresse     text NOT NULL,
    objet       text NOT NULL DEFAULT ''
);
ALTER TABLE admin_journal ADD COLUMN IF NOT EXISTS compte text NOT NULL DEFAULT '';

-- Les articles du site. `adresse` vaut NULL tant qu'elle n'est pas saisie : UNIQUE
-- accepte alors plusieurs brouillons sans adresse. `version` sert au verrou optimiste.
CREATE TABLE IF NOT EXISTS articles (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    adresse     text UNIQUE,
    titre       text NOT NULL DEFAULT '',
    resume      text NOT NULL DEFAULT '',
    auteur      text NOT NULL DEFAULT '',
    texte       text NOT NULL DEFAULT '',
    alt         text NOT NULL DEFAULT '',
    video       text NOT NULL DEFAULT '',
    publie_le   timestamptz,
    retire      boolean NOT NULL DEFAULT false,
    version     int NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS articles_publie_le ON articles (publie_le DESC, id);
-- Le texte mis en forme (ADR 0180). NULL : l'article date de l'ancienne syntaxe, restée
-- telle quelle dans `texte`, et sa conversion reste à faire.
ALTER TABLE articles ADD COLUMN IF NOT EXISTS texte_html text;

-- Un fichier par genre et par article. L'identifiant change à chaque dépôt : une
-- adresse de fichier ne désigne jamais deux contenus.
CREATE TABLE IF NOT EXISTS articles_fichiers (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    article_id  uuid NOT NULL REFERENCES articles (id) ON DELETE CASCADE,
    genre       text NOT NULL CHECK (genre IN ('image', 'pdf')),
    type_mime   text NOT NULL,
    octets      bytea NOT NULL,
    taille      int NOT NULL,
    UNIQUE (article_id, genre)
);
-- Hors ligne et non compressé : substring() lit une tranche sans relire tout le fichier.
ALTER TABLE articles_fichiers ALTER COLUMN octets SET STORAGE EXTERNAL;

-- Les images placées dans le texte. `citee_le` : le dernier enregistrement qui citait
-- l'image, ou son dépôt ; une image que plus aucun texte ne cite s'efface un jour après.
CREATE TABLE IF NOT EXISTS articles_images (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    article_id  uuid NOT NULL REFERENCES articles (id) ON DELETE CASCADE,
    type_mime   text NOT NULL,
    octets      bytea NOT NULL,
    taille      int NOT NULL,
    citee_le    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS articles_images_article ON articles_images (article_id);
ALTER TABLE articles_images ALTER COLUMN octets SET STORAGE EXTERNAL;
"""


@dataclass(frozen=True)
class ReglagesBase:
    hote: str
    base: str
    utilisateur: str
    mot_de_passe: str
    port: int = 5432

    @staticmethod
    def depuis_environnement() -> "ReglagesBase | None":
        """Rend None si la base n'est pas configurée : le devis est alors fermé."""
        noms = ("SITE_PG_HOTE", "SITE_PG_BASE", "SITE_PG_UTILISATEUR", "SITE_PG_MOT_DE_PASSE")
        if not all(os.environ.get(n) for n in noms):
            return None
        return ReglagesBase(
            hote=os.environ["SITE_PG_HOTE"],
            base=os.environ["SITE_PG_BASE"],
            utilisateur=os.environ["SITE_PG_UTILISATEUR"],
            mot_de_passe=os.environ["SITE_PG_MOT_DE_PASSE"],
            port=int(os.environ.get("SITE_PG_PORT", "5432")),
        )


class Base:
    def __init__(self, reglages: ReglagesBase) -> None:
        self._reglages = reglages
        self._schema_pose = False
        self._verrou = threading.Lock()

    @contextmanager
    def connexion(self) -> Iterator[psycopg.Connection]:
        """Une connexion, transaction validée à la sortie, annulée sur erreur.

        Toute erreur de la base devient `DepotIndisponible` : les couches au-dessus
        n'ont pas à connaître psycopg pour décider quoi répondre.
        """
        r = self._reglages
        try:
            with psycopg.connect(host=r.hote, port=r.port, dbname=r.base, user=r.utilisateur,
                                 password=r.mot_de_passe, connect_timeout=5) as cnx:
                if not self._schema_pose:
                    with self._verrou:
                        # Relu après le verrou : un autre fil a pu poser le schéma
                        # pendant l'attente. Le schéma est VALIDÉ avant que
                        # l'indicateur ne tombe : si l'opération qui suit échoue,
                        # la transaction annulée n'emporte pas les tables, et
                        # l'indicateur ne mentirait pas pour la vie du processus.
                        if not self._schema_pose:
                            cnx.execute(SCHEMA)
                            cnx.execute("INSERT INTO admin_otp (id, dernier_pas) VALUES (1, 0) "
                                        "ON CONFLICT (id) DO NOTHING")
                            # Le pas déjà consommé par admin est repris, jamais écrasé
                            # aux démarrages suivants : un code ne doit pas redevenir valide.
                            cnx.execute("INSERT INTO admin_otp_comptes (compte, dernier_pas) "
                                        "SELECT 'admin', dernier_pas FROM admin_otp WHERE id = 1 "
                                        "ON CONFLICT (compte) DO NOTHING")
                            cnx.execute("INSERT INTO admin_otp_comptes (compte, dernier_pas) "
                                        "VALUES ('redaction', 0) ON CONFLICT (compte) DO NOTHING")
                            convertis_les_articles(cnx)
                            cnx.commit()
                            self._schema_pose = True
                yield cnx
        except (psycopg.Error, OSError) as echec:
            raise DepotIndisponible(type(echec).__name__) from echec
