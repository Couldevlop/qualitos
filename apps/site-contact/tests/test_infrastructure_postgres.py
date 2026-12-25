"""Les adaptateurs PostgreSQL, contre une vraie base."""

from datetime import datetime, timedelta, timezone

import pytest
import psycopg
from psycopg.types.json import Jsonb

from app.admin.domaine import EntreeJournal, Role
from app.admin.infrastructure import DepotSecuritePostgres
from app.base import Base, ReglagesBase
from app.devis.domaine import DemandeDevis, Filtre, IssueAlerte
from app.devis.infrastructure import DepotDevisPostgres
from app.erreurs import DepotIndisponible
from tests.faux import DEVIS

T0 = datetime(2026, 12, 1, 9, 0, tzinfo=timezone.utc)


def demande(**modifs):
    return DemandeDevis.depuis({**DEVIS, **modifs})


def test_une_demande_enregistree_se_relit_a_l_identique(base):
    depot = DepotDevisPostgres(base)
    identifiant = depot.enregistre(demande(), T0)
    dossier = depot.lis(identifiant)
    assert dossier.demande == demande()
    assert dossier.statut == "nouveau"
    assert dossier.note == ""
    assert dossier.recue_le == T0


def test_la_liste_va_des_plus_recentes_aux_plus_anciennes_et_filtre(base):
    depot = DepotDevisPostgres(base)
    a = depot.enregistre(demande(offre="site"), T0)
    b = depot.enregistre(demande(offre="groupe"), T0 + timedelta(days=2))
    c = depot.enregistre(demande(offre="site"), T0 + timedelta(days=5))
    depot.suit(c, "clos", "", T0)
    assert [d.identifiant for d in depot.liste(Filtre(), 10)] == [c, b, a]
    assert [d.identifiant for d in depot.liste(Filtre(offre="site"), 10)] == [c, a]
    assert [d.identifiant for d in depot.liste(Filtre(statut="clos"), 10)] == [c]
    assert [d.identifiant for d in depot.liste(Filtre(du=T0 + timedelta(days=1),
                                                       au=T0 + timedelta(days=3)), 10)] == [b]
    assert len(depot.liste(Filtre(), 2)) == 2


def test_un_filtre_ne_peut_pas_injecter_de_sql(base):
    depot = DepotDevisPostgres(base)
    depot.enregistre(demande(), T0)
    assert depot.liste(Filtre(offre="x' OR '1'='1"), 10) == []


def test_le_suivi_modifie_statut_et_note(base):
    depot = DepotDevisPostgres(base)
    identifiant = depot.enregistre(demande(), T0)
    assert depot.suit(identifiant, "proforma", "envoyée", T0)
    dossier = depot.lis(identifiant)
    assert (dossier.statut, dossier.note) == ("proforma", "envoyée")


def test_un_identifiant_inconnu_ou_illisible_ne_trouve_rien(base):
    depot = DepotDevisPostgres(base)
    assert depot.lis("pas-un-uuid") is None
    assert depot.lis("00000000-0000-0000-0000-000000000000") is None
    assert not depot.suit("pas-un-uuid", "clos", "", T0)
    assert not depot.suit("00000000-0000-0000-0000-000000000000", "clos", "", T0)


def test_la_purge_n_efface_que_les_demandes_anterieures(base):
    depot = DepotDevisPostgres(base)
    depot.enregistre(demande(organisation="Ancienne"), T0)
    garde = depot.enregistre(demande(organisation="Récente"), T0 + timedelta(days=40))
    assert depot.purge(T0 + timedelta(days=30)) == 1
    assert [d.identifiant for d in depot.liste(Filtre(), 10)] == [garde]


def test_une_demande_neuve_a_une_issue_inconnue_jusqu_a_ce_qu_elle_soit_notee(base):
    depot = DepotDevisPostgres(base)
    identifiant = depot.enregistre(demande(), T0)
    assert depot.lis(identifiant).alerte == IssueAlerte()
    depot.note_alerte(identifiant, IssueAlerte.envoyee(T0 + timedelta(seconds=2)))
    assert depot.lis(identifiant).alerte == IssueAlerte("envoyee", T0 + timedelta(seconds=2), "")


def test_un_echec_note_se_relit_dans_la_liste_et_la_fiche_sans_toucher_au_suivi(base):
    depot = DepotDevisPostgres(base)
    identifiant = depot.enregistre(demande(), T0)
    depot.note_alerte(identifiant, IssueAlerte.echec(T0, "SMTPServerDisconnected"))
    attendu = IssueAlerte("echec", T0, "SMTPServerDisconnected")
    assert depot.lis(identifiant).alerte == attendu
    assert depot.liste(Filtre(), 10)[0].alerte == attendu
    with base.connexion() as cnx:
        assert cnx.execute("SELECT maj_le FROM demandes_devis").fetchone() == (None,)


def test_une_table_anterieure_recoit_les_colonnes_et_ses_demandes_restent_inconnues(base):
    # La table telle que la créait la version précédente, avec une demande déjà
    # reçue : le démarrage suivant doit ajouter les colonnes sans rien inventer.
    with base.connexion() as cnx:
        cnx.execute("DROP TABLE demandes_devis")
        cnx.execute("""
            CREATE TABLE demandes_devis (
                id uuid PRIMARY KEY DEFAULT gen_random_uuid(), recue_le timestamptz NOT NULL,
                statut text NOT NULL DEFAULT 'nouveau', note text NOT NULL DEFAULT '',
                maj_le timestamptz, offre text NOT NULL, reponses jsonb NOT NULL)""")
        identifiant = str(cnx.execute(
            "INSERT INTO demandes_devis (recue_le, offre, reponses) VALUES (%s, %s, %s) RETURNING id",
            (T0, "industrie", Jsonb(demande().en_dict()))).fetchone()[0])
    redemarree = DepotDevisPostgres(Base(base._reglages))
    assert redemarree.lis(identifiant).alerte == IssueAlerte()
    assert [d.alerte for d in redemarree.liste(Filtre(), 10)] == [IssueAlerte()]
    assert redemarree.lis(identifiant).demande == demande()


def test_les_echecs_se_comptent_par_cle_et_par_fenetre(base):
    depot = DepotSecuritePostgres(base)
    depot.note_echec("10.0.0.0/24", T0)
    depot.note_echec("10.0.0.0/24", T0 + timedelta(minutes=10))
    depot.note_echec("*", T0)
    assert depot.echecs("10.0.0.0/24", T0 - timedelta(minutes=1)) == 2
    assert depot.echecs("10.0.0.0/24", T0 + timedelta(minutes=5)) == 1
    depot.efface_echecs("10.0.0.0/24")
    assert depot.echecs("10.0.0.0/24", T0 - timedelta(minutes=1)) == 0
    assert depot.echecs("*", T0 - timedelta(minutes=1)) == 1


def test_un_echec_de_plus_d_un_jour_est_oublie(base):
    depot = DepotSecuritePostgres(base)
    depot.note_echec("a", T0)
    depot.note_echec("a", T0 + timedelta(days=2))
    assert depot.echecs("a", T0 - timedelta(days=10)) == 1


def test_un_pas_ne_se_consomme_qu_une_fois_et_seulement_en_avancant(base):
    depot = DepotSecuritePostgres(base)
    assert depot.dernier_pas(Role.ADMIN) == 0
    assert depot.consomme_pas(Role.ADMIN, 100)
    assert depot.dernier_pas(Role.ADMIN) == 100
    assert not depot.consomme_pas(Role.ADMIN, 100)
    assert not depot.consomme_pas(Role.ADMIN, 99)
    assert depot.consomme_pas(Role.ADMIN, 101)


def test_chaque_compte_a_son_propre_dernier_pas(base):
    depot = DepotSecuritePostgres(base)
    assert depot.consomme_pas(Role.ADMIN, 500)
    assert depot.dernier_pas(Role.REDACTION) == 0
    assert depot.consomme_pas(Role.REDACTION, 500)
    assert depot.dernier_pas(Role.ADMIN) == 500


def test_le_schema_pose_sur_l_ancien_format_conserve_le_pas_et_le_journal(base):
    r = base._reglages
    with psycopg.connect(host=r.hote, port=r.port, dbname=r.base, user=r.utilisateur,
                         password=r.mot_de_passe) as cnx:
        cnx.execute("CREATE TABLE admin_otp (id smallint PRIMARY KEY CHECK (id = 1), dernier_pas bigint NOT NULL)")
        cnx.execute("INSERT INTO admin_otp (id, dernier_pas) VALUES (1, 42)")
        cnx.execute("CREATE TABLE admin_journal (id bigserial PRIMARY KEY, instant timestamptz NOT NULL, "
                    "evenement text NOT NULL, resultat text NOT NULL, adresse text NOT NULL, "
                    "objet text NOT NULL DEFAULT '')")
        cnx.execute("INSERT INTO admin_journal (instant, evenement, resultat, adresse) "
                    "VALUES (%s, 'connexion', 'acceptée', '10.0.0.0/24')", (T0,))
    depot = DepotSecuritePostgres(base)
    assert depot.dernier_pas(Role.ADMIN) == 42
    assert depot.dernier_pas(Role.REDACTION) == 0
    assert [(e.evenement, e.compte) for e in depot.journal(10)] == [("connexion", "")]


def test_le_schema_se_repose_sans_ecraser_les_pas_deja_consommes(base):
    depot = DepotSecuritePostgres(base)
    assert depot.consomme_pas(Role.ADMIN, 7)
    assert depot.consomme_pas(Role.REDACTION, 9)
    redemarre = DepotSecuritePostgres(Base(base._reglages))
    assert redemarre.dernier_pas(Role.ADMIN) == 7
    assert redemarre.dernier_pas(Role.REDACTION) == 9


def test_le_compte_du_journal_se_relit(base):
    depot = DepotSecuritePostgres(base)
    depot.journalise(EntreeJournal(T0, "connexion", "acceptée", "10.0.0.0/24", compte="redaction"))
    assert depot.journal(1)[0].compte == "redaction"


def test_le_journal_rend_les_derniers_evenements_d_abord(base):
    depot = DepotSecuritePostgres(base)
    depot.journalise(EntreeJournal(T0, "connexion", "refusée", "10.0.0.0/24"))
    depot.journalise(EntreeJournal(T0, "export CSV", "2 demande(s)", "10.0.0.0/24", "x"))
    entrees = depot.journal(10)
    assert [x.evenement for x in entrees] == ["export CSV", "connexion"]
    assert entrees[0].objet == "x"
    assert len(depot.journal(1)) == 1


def test_un_premier_acces_qui_echoue_laisse_le_schema_en_place(base):
    # Le schéma est validé avant que l'indicateur ne tombe : si l'opération
    # qui l'a posé échoue ensuite, la transaction annulée ne doit pas emporter
    # les tables avec elle, sous peine de ne plus jamais les recréer.
    with pytest.raises(RuntimeError):
        with base.connexion():
            raise RuntimeError("l'opération échoue après la pose du schéma")
    with base.connexion() as cnx:
        assert cnx.execute("SELECT count(*) FROM demandes_devis").fetchone()[0] == 0
        assert cnx.execute("SELECT count(*) FROM admin_otp_comptes").fetchone()[0] == 2


def test_une_base_injoignable_devient_depot_indisponible():
    base = Base(ReglagesBase(hote="127.0.0.1", base="x", utilisateur="x", mot_de_passe="x", port=1))
    with pytest.raises(DepotIndisponible):
        DepotDevisPostgres(base).liste(Filtre(), 1)


def test_la_configuration_de_la_base_se_lit_dans_l_environnement(monkeypatch):
    for nom in ("SITE_PG_HOTE", "SITE_PG_BASE", "SITE_PG_UTILISATEUR", "SITE_PG_MOT_DE_PASSE", "SITE_PG_PORT"):
        monkeypatch.delenv(nom, raising=False)
    assert ReglagesBase.depuis_environnement() is None
    monkeypatch.setenv("SITE_PG_HOTE", "h")
    monkeypatch.setenv("SITE_PG_BASE", "b")
    monkeypatch.setenv("SITE_PG_UTILISATEUR", "u")
    monkeypatch.setenv("SITE_PG_MOT_DE_PASSE", "m")
    assert ReglagesBase.depuis_environnement() == ReglagesBase("h", "b", "u", "m", 5432)
