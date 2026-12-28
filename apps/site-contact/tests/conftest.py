"""La base de test : un vrai PostgreSQL, pas une doublure.

Les adaptateurs SQL ne se testent que contre la base qu'ils visent ; un faux
curseur ferait passer la couverture sans rien prouver de la requête. La CI
démarre un PostgreSQL à côté du conteneur de test (voir le job « Formulaire de
contact » de .github/workflows/ci.yml) et passe ses coordonnées par
l'environnement. Sans elles, les tests de base sont sautés — et la couverture
exigée par la CI échoue, ce qui empêche de l'oublier.
"""

import os

import pytest

from app.base import Base, ReglagesBase



@pytest.fixture
def base():
    hote = os.environ.get("SITE_PG_TEST_HOTE")
    if not hote:
        pytest.skip("SITE_PG_TEST_HOTE absent : pas de PostgreSQL de test")
    reglages = ReglagesBase(hote=hote, base=os.environ.get("SITE_PG_TEST_BASE", "essai"),
                            utilisateur=os.environ.get("SITE_PG_TEST_UTILISATEUR", "postgres"),
                            mot_de_passe=os.environ.get("SITE_PG_TEST_MOT_DE_PASSE", "essai"),
                            port=int(os.environ.get("SITE_PG_TEST_PORT", "5432")))
    neuve = Base(reglages)
    with neuve.connexion() as cnx:
        cnx.execute("DROP TABLE IF EXISTS articles_images, articles_fichiers, articles, demandes_devis, admin_otp, admin_otp_comptes, admin_echecs, admin_journal")
    return Base(reglages)
