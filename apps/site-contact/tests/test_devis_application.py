"""Les cas d'usage du devis, sur un dépôt en mémoire."""

import csv
import io
import logging

import pytest

from app.courriel import EnvoiImpossible
from app.devis.application import ServiceDevis, cellule, filtre_depuis
from app.devis.domaine import DemandeDevis, Filtre, IssueAlerte, TransitionInvalide
from app.erreurs import DepotIndisponible
from tests.faux import DEVIS, DepotDevisMemoire, HorlogeUtc


class Espion:
    def __init__(self, echoue=False):
        self.envoyees = []
        self.echoue = echoue

    def envoie(self, demande):
        if self.echoue:
            raise EnvoiImpossible("relais injoignable")
        self.envoyees.append(demande)


def service(depot=None, espion=None, horloge=None, conservation=None):
    return ServiceDevis(depot or DepotDevisMemoire(), espion or Espion(), horloge or HorlogeUtc(), conservation)


def demande(**modifs):
    return DemandeDevis.depuis({**DEVIS, **modifs})


def test_une_demande_est_enregistree_puis_envoyee():
    depot, espion = DepotDevisMemoire(), Espion()
    identifiant = service(depot, espion).recois(demande())
    assert identifiant in depot.dossiers
    assert depot.dossiers[identifiant].statut == "nouveau"
    assert len(espion.envoyees) == 1


def test_un_relais_en_panne_ne_perd_pas_la_demande_enregistree(caplog):
    depot = DepotDevisMemoire()
    with caplog.at_level(logging.ERROR):
        identifiant = service(depot, Espion(echoue=True)).recois(demande())
    assert identifiant in depot.dossiers
    assert "courriel non parti" in caplog.text
    assert "Claire" not in caplog.text


def test_une_base_en_panne_n_empeche_pas_le_courriel():
    espion = Espion()
    assert service(DepotDevisMemoire(panne=True), espion).recois(demande()) is None
    assert len(espion.envoyees) == 1


def test_base_et_relais_en_panne_l_echec_remonte():
    with pytest.raises(EnvoiImpossible):
        service(DepotDevisMemoire(panne=True), Espion(echoue=True)).recois(demande())


def test_sans_duree_de_conservation_rien_n_est_efface():
    depot, horloge = DepotDevisMemoire(), HorlogeUtc()
    s = service(depot, horloge=horloge)
    s.recois(demande())
    horloge.avance(days=10_000)
    s.recois(demande())
    assert len(depot.dossiers) == 2
    assert s.purge() == 0


def test_la_duree_de_conservation_efface_les_demandes_echues(caplog):
    depot, horloge = DepotDevisMemoire(), HorlogeUtc()
    s = service(depot, horloge=horloge, conservation=30)
    s.recois(demande(organisation="Ancienne"))
    horloge.avance(days=31)
    with caplog.at_level(logging.INFO):
        s.recois(demande(organisation="Récente"))
    assert [x.demande.organisation for x in depot.dossiers.values()] == ["Récente"]
    assert "effacée" in caplog.text


def test_la_liste_et_la_lecture_passent_par_le_depot():
    depot = DepotDevisMemoire()
    s = service(depot)
    identifiant = s.recois(demande())
    assert [x.identifiant for x in s.liste(Filtre())] == [identifiant]
    assert s.lis(identifiant).demande.nom == "Claire Vidal"


def test_le_suivi_valide_le_statut_avant_d_ecrire():
    depot = DepotDevisMemoire()
    s = service(depot)
    identifiant = s.recois(demande())
    assert s.suis(identifiant, "proforma", "envoyée le 15")
    assert depot.dossiers[identifiant].statut == "proforma"
    with pytest.raises(TransitionInvalide):
        s.suis(identifiant, "inconnu", "")
    assert not s.suis("absent", "clos", "")


@pytest.mark.parametrize("valeur, attendu", [
    ("=HYPERLINK(\"x\")", "'=HYPERLINK(\"x\")"), ("+33 6", "'+33 6"), ("-1", "'-1"),
    ("@SUM(A1)", "'@SUM(A1)"), ("\tx", "'\tx"), ("\rx", "'\rx"), ("normal", "normal"),
    (None, ""), (12, "12"),
])
def test_une_cellule_qui_ressemble_a_une_formule_est_neutralisee(valeur, attendu):
    assert cellule(valeur) == attendu


def test_l_export_csv_neutralise_les_formules_et_garde_une_ligne_par_demande():
    s = service()
    s.recois(demande(organisation="=CMD|' /C calc'!A0", telephone="+33601020304"))
    s.recois(demande(organisation="Seconde"))
    texte, nombre = s.export_csv(Filtre())
    assert nombre == 2
    assert texte.startswith("﻿")
    lignes = list(csv.reader(io.StringIO(texte.lstrip("﻿")), delimiter=";"))
    assert len(lignes) == 3
    assert lignes[0][0] == "Reçue le"
    assert "Contact — Organisation" in lignes[0]
    colonne = lignes[0].index("Contact — Organisation")
    valeurs = {lignes[1][colonne], lignes[2][colonne]}
    assert valeurs == {"'=CMD|' /C calc'!A0", "Seconde"}
    telephone = lignes[0].index("Contact — Téléphone")
    assert "'+33601020304" in {lignes[1][telephone], lignes[2][telephone]}
    for ligne in lignes[1:]:
        assert not any(c.startswith(("=", "+", "-", "@")) for c in ligne)


def test_un_export_vide_garde_son_entete():
    texte, nombre = service().export_csv(Filtre())
    assert nombre == 0
    assert texte == "﻿Reçue le;Statut;Note interne\r\n"


def test_les_filtres_inconnus_sont_ignores_et_les_dates_bornent_la_journee():
    f = filtre_depuis("clos", "site", "2026-12-01", "2026-12-15")
    assert (f.statut, f.offre) == ("clos", "site")
    assert f.du.isoformat() == "2026-12-01T00:00:00+00:00"
    assert f.au.isoformat() == "2026-12-16T00:00:00+00:00"
    vide = filtre_depuis("perdu", "' OR 1=1 --", "hier", "")
    assert vide == Filtre()


# --- l'issue du courriel d'alerte ---------------------------------------------

class DepotQuiTombeApresEnregistrement(DepotDevisMemoire):
    """Enregistre, puis tombe : la base lâche entre l'insertion et la note d'issue."""

    def note_alerte(self, identifiant, issue):
        raise DepotIndisponible("panne simulée")


def test_un_envoi_reussi_est_note_avec_sa_date_et_journalise_sans_donnee_personnelle(caplog):
    depot, horloge = DepotDevisMemoire(), HorlogeUtc()
    with caplog.at_level(logging.INFO, logger="site-contact.devis"):
        identifiant = service(depot, horloge=horloge).recois(demande())
    assert depot.dossiers[identifiant].alerte == IssueAlerte("envoyee", horloge(), "")
    assert f"devis {identifiant} : courriel d'alerte envoyé" in caplog.text
    assert "Claire" not in caplog.text and "fonderie" not in caplog.text.lower()


def test_un_envoi_en_echec_est_note_avec_sa_date_et_sa_raison_sans_secret():
    class RelaisBavard:
        def envoie(self, demande):
            raise EnvoiImpossible("(535, b'auth failed for compte@relais mdp=s3cr3t')",
                                  "SMTPAuthenticationError (535)")

    depot, horloge = DepotDevisMemoire(), HorlogeUtc()
    identifiant = service(depot, RelaisBavard(), horloge).recois(demande())
    alerte = depot.dossiers[identifiant].alerte
    assert (alerte.etat, alerte.le, alerte.raison) == ("echec", horloge(), "SMTPAuthenticationError (535)")
    assert "s3cr3t" not in repr(alerte)


def test_un_echec_sans_motif_reste_note_en_echec():
    depot = DepotDevisMemoire()
    identifiant = service(depot, Espion(echoue=True)).recois(demande())
    assert depot.dossiers[identifiant].alerte.etat == "echec"
    assert depot.dossiers[identifiant].alerte.raison == "raison non précisée"


def test_une_base_en_panne_journalise_l_envoi_sans_rien_noter(caplog):
    espion = Espion()
    with caplog.at_level(logging.INFO, logger="site-contact.devis"):
        assert service(DepotDevisMemoire(panne=True), espion).recois(demande()) is None
    assert len(espion.envoyees) == 1
    assert "devis non enregistré : courriel d'alerte envoyé" in caplog.text


@pytest.mark.parametrize("echoue", [False, True])
def test_une_base_qui_tombe_avant_la_note_ne_change_rien_pour_le_visiteur(caplog, echoue):
    depot = DepotQuiTombeApresEnregistrement()
    with caplog.at_level(logging.ERROR, logger="site-contact.devis"):
        identifiant = service(depot, Espion(echoue=echoue)).recois(demande())
    assert identifiant in depot.dossiers
    assert depot.dossiers[identifiant].alerte.etat == "inconnue"
    assert "issue du courriel d'alerte non notée" in caplog.text
