"""La route publique du questionnaire de devis, de bout en bout, sans base ni relais."""

import logging

import pytest
from fastapi.testclient import TestClient

from app.api import construis
from app.courriel import EnvoiImpossible
from app.debit import Debit, DebitGlobal
from app.devis.application import ServiceDevis
from app.jeton import DELAI_MINIMAL_S, Jetons
from tests.faux import DEVIS, DepotDevisMemoire, HorlogeUtc
from tests.test_api import Horloge


class Espion:
    def __init__(self, echoue=False):
        self.envoyees = []
        self.echoue = echoue

    def envoie(self, demande):
        if self.echoue:
            raise EnvoiImpossible("relais injoignable")
        self.envoyees.append(demande)


@pytest.fixture
def horloge():
    return Horloge()


@pytest.fixture
def jetons(horloge):
    return Jetons(horloge=horloge)


def application(jetons, depot=None, espion=None, debit=None, plafond=None):
    espion = espion or Espion()
    depot = depot if depot is not None else DepotDevisMemoire()
    devis = ServiceDevis(depot, espion, HorlogeUtc(), None)
    client = TestClient(construis(expediteur=espion, debit=debit or Debit(100, 3600),
                                  global_=plafond or DebitGlobal(100, 3600), jetons=jetons, devis=devis))
    return client, depot, espion


def un_jeton(client, horloge):
    valeur = client.get("/api/contact/jeton").json()["jeton"]
    horloge.avance(DELAI_MINIMAL_S + 1)
    return valeur


def test_un_devis_valide_est_conserve_et_envoye(jetons, horloge, caplog):
    client, depot, espion = application(jetons)
    with caplog.at_level(logging.INFO):
        r = client.post("/api/contact/devis", json={**DEVIS, "jeton": un_jeton(client, horloge)})
    assert r.status_code == 202
    assert len(depot.dossiers) == 1
    assert espion.envoyees[0].organisation == "Fonderie du Nord"
    assert "claire" not in caplog.text.lower()


def test_un_champ_hors_liste_est_refuse_en_le_nommant(jetons, horloge):
    client, depot, _ = application(jetons)
    r = client.post("/api/contact/devis", json={**DEVIS, "offre": "gratuite", "jeton": un_jeton(client, horloge)})
    assert r.status_code == 422
    assert r.json()["champ"] == "offre"
    assert not depot.dossiers


def test_sans_jeton_le_devis_est_refuse(jetons):
    client, depot, _ = application(jetons)
    r = client.post("/api/contact/devis", json=DEVIS)
    assert r.status_code == 400
    assert "Vos réponses sont conservées" in r.json()["message"]
    assert not depot.dossiers


def test_un_devis_soumis_trop_vite_est_refuse_sans_le_dire(jetons):
    client, _, _ = application(jetons)
    valeur = client.get("/api/contact/jeton").json()["jeton"]
    r = client.post("/api/contact/devis", json={**DEVIS, "jeton": valeur})
    assert r.status_code == 400
    assert "vite" not in r.json()["message"]


def test_le_piege_a_robots_fait_semblant_d_accepter(jetons, horloge):
    client, depot, espion = application(jetons)
    r = client.post("/api/contact/devis", json={**DEVIS, "piege": "x", "jeton": un_jeton(client, horloge)})
    assert r.status_code == 202
    assert not depot.dossiers and not espion.envoyees


@pytest.mark.parametrize("corps", [b"{", b"[1]"])
def test_un_corps_illisible_est_refuse(jetons, corps):
    client, _, _ = application(jetons)
    r = client.post("/api/contact/devis", content=corps, headers={"Content-Type": "application/json"})
    assert r.status_code == 400


def test_un_corps_trop_gros_est_refuse(jetons):
    client, _, _ = application(jetons)
    r = client.post("/api/contact/devis", content=b"x" * (33 * 1024))
    assert r.status_code == 413


def test_la_limite_de_debit_s_applique_au_devis(jetons, horloge):
    client, _, _ = application(jetons, debit=Debit(1, 3600))
    jeton = un_jeton(client, horloge)
    assert client.post("/api/contact/devis", json={**DEVIS, "jeton": jeton}).status_code == 202
    assert client.post("/api/contact/devis", json={**DEVIS, "jeton": jeton}).status_code == 429


def test_le_plafond_global_s_applique_au_devis(jetons, horloge):
    client, _, _ = application(jetons, plafond=DebitGlobal(1, 3600))
    jeton = un_jeton(client, horloge)
    assert client.post("/api/contact/devis", json={**DEVIS, "jeton": jeton}).status_code == 202
    assert client.post("/api/contact/devis", json={**DEVIS, "jeton": jeton}).status_code == 429


def test_base_et_relais_en_panne_donnent_une_issue(jetons, horloge):
    client, _, _ = application(jetons, depot=DepotDevisMemoire(panne=True), espion=Espion(echoue=True))
    r = client.post("/api/contact/devis", json={**DEVIS, "jeton": un_jeton(client, horloge)})
    assert r.status_code == 502
    assert "contact@qualitos.fr" in r.json()["message"]


def test_base_seule_en_panne_le_devis_part_quand_meme(jetons, horloge):
    client, _, espion = application(jetons, depot=DepotDevisMemoire(panne=True))
    r = client.post("/api/contact/devis", json={**DEVIS, "jeton": un_jeton(client, horloge)})
    assert r.status_code == 202
    assert len(espion.envoyees) == 1


def test_sans_base_configuree_le_devis_est_ferme_et_la_demonstration_marche(jetons, horloge, monkeypatch):
    for nom in ("SITE_PG_HOTE", "SITE_PG_BASE", "SITE_PG_UTILISATEUR", "SITE_PG_MOT_DE_PASSE"):
        monkeypatch.delenv(nom, raising=False)
    espion = Espion()
    client = TestClient(construis(expediteur=espion, debit=Debit(100, 3600),
                                  global_=DebitGlobal(100, 3600), jetons=jetons))
    jeton = un_jeton(client, horloge)
    r = client.post("/api/contact/devis", json={**DEVIS, "jeton": jeton})
    assert r.status_code == 503
    assert "contact@qualitos.fr" in r.json()["message"]
    r = client.post("/api/contact", json={"nom": "Claire", "courriel": "c@f.fr", "jeton": jeton})
    assert r.status_code == 202
    assert client.get("/api/contact/admin/connexion").status_code == 404
