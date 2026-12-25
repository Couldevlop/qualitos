"""Les règles de sécurité de l'administration : domaine, application, adaptateurs."""

import hashlib
from datetime import timedelta

import pyotp
import pytest
from argon2 import PasswordHasher

from app.admin.application import Compte, Issue, ServiceConnexion, Sessions, cle_compte
from app.admin.domaine import PolitiqueVerrou, Role, Session, pas_accepte, tronque_adresse
from app.admin.infrastructure import (
    OtpPyotp,
    ReglagesAdmin,
    VerificateurArgon2,
    secret_otp_valide,
)
from app.erreurs import DepotIndisponible
from tests.faux import DepotSecuriteMemoire, HorlogeUtc

SECRET = pyotp.random_base32(32)
HACHE = PasswordHasher(time_cost=1, memory_cost=8192, parallelism=1).hash("phrase de passe longue")
SECRET2 = pyotp.random_base32(32)
HACHE2 = PasswordHasher(time_cost=1, memory_cost=8192, parallelism=1).hash("autre phrase de passe")


# --- domaine -----------------------------------------------------------------

@pytest.mark.parametrize("adresse, reseau", [
    ("203.0.113.57", "203.0.113.0/24"),
    ("2001:db8:abcd:12:1:2:3:4", "2001:db8:abcd::/48"),
    ("n'importe quoi", "inconnue"),
])
def test_l_adresse_journalisee_est_tronquee_au_reseau(adresse, reseau):
    assert tronque_adresse(adresse) == reseau


def test_le_verrou_suit_les_deux_compteurs():
    p = PolitiqueVerrou(max_par_adresse=5, max_global=20)
    assert not p.verrouille(4, 19)
    assert p.verrouille(5, 0)
    assert p.verrouille(0, 20)


def test_un_code_n_est_accepte_que_pour_un_pas_neuf():
    attendus = {9: "111111", 10: "222222", 11: "333333"}
    assert pas_accepte("222222", attendus, 0) == 10
    assert pas_accepte("222222", attendus, 10) is None  # rejeu
    assert pas_accepte("333333", attendus, 10) == 11
    assert pas_accepte("999999", attendus, 0) is None


@pytest.mark.parametrize("code", ["", "12345", "1234567", "12a456", "222 22"])
def test_un_code_mal_forme_est_refuse(code):
    assert pas_accepte(code, {10: "222222"}, 0) is None


def test_une_session_expire_par_inactivite_ou_par_age():
    h = HorlogeUtc()
    s = Session("id", "csrf", True, h(), h())
    assert not s.expiree(h(), timedelta(minutes=15), timedelta(hours=4))
    assert s.expiree(h() + timedelta(minutes=16), timedelta(minutes=15), timedelta(hours=4))
    s.vue_le = h() + timedelta(hours=4)
    assert s.expiree(h() + timedelta(hours=4, minutes=1), timedelta(minutes=15), timedelta(hours=4))


def test_le_jeton_csrf_se_compare_exactement():
    s = Session("id", "attendu", True, HorlogeUtc()(), HorlogeUtc()())
    assert s.jeton_valide("attendu")
    assert not s.jeton_valide("")
    assert not s.jeton_valide("autre")


# --- application : connexion -----------------------------------------------------

@pytest.fixture
def horloge():
    return HorlogeUtc()


@pytest.fixture
def depot():
    return DepotSecuriteMemoire()


@pytest.fixture
def connexion(horloge, depot):
    return ServiceConnexion([Compte(Role.ADMIN, "fondateur", VerificateurArgon2(HACHE), OtpPyotp(SECRET))],
                            depot, horloge)


def code(horloge, decalage=0):
    return OtpPyotp(SECRET).code_au_pas(int(horloge().timestamp()) // 30 + decalage)


def test_les_deux_facteurs_justes_ouvrent(connexion, horloge, depot):
    assert connexion.connecte("fondateur", "phrase de passe longue", code(horloge), "203.0.113.5")[0] is Issue.ACCEPTEE
    assert depot.entrees[-1].resultat == "acceptée"
    assert depot.entrees[-1].adresse == "203.0.113.0/24"


def test_le_mot_de_passe_seul_ne_suffit_pas(connexion):
    assert connexion.connecte("fondateur", "phrase de passe longue", "", "203.0.113.5")[0] is Issue.REFUSEE


@pytest.mark.parametrize("identifiant, mot_de_passe", [
    ("fondateur", "mauvais"), ("autre", "phrase de passe longue"),
])
def test_un_seul_facteur_faux_suffit_a_refuser(connexion, horloge, depot, identifiant, mot_de_passe):
    assert connexion.connecte(identifiant, mot_de_passe, code(horloge), "203.0.113.5")[0] is Issue.REFUSEE
    # Le code juste n'a pas été brûlé par la tentative ratée.
    assert depot.dernier_pas(Role.ADMIN) == 0


def test_un_code_faux_est_refuse(connexion):
    assert connexion.connecte("fondateur", "phrase de passe longue", "000000", "1.2.3.4")[0] in (Issue.REFUSEE,)


def test_un_code_rejoue_est_refuse(connexion, horloge):
    valeur = code(horloge)
    assert connexion.connecte("fondateur", "phrase de passe longue", valeur, "1.2.3.4")[0] is Issue.ACCEPTEE
    assert connexion.connecte("fondateur", "phrase de passe longue", valeur, "1.2.3.4")[0] is Issue.REFUSEE


def test_un_code_d_un_pas_d_ecart_est_tolere_mais_pas_deux(connexion, horloge):
    assert connexion.connecte("fondateur", "phrase de passe longue", code(horloge, -2), "1.2.3.4")[0] is Issue.REFUSEE
    assert connexion.connecte("fondateur", "phrase de passe longue", code(horloge, -1), "1.2.3.4")[0] is Issue.ACCEPTEE


def test_cinq_echecs_verrouillent_le_reseau_sans_verifier_puis_le_verrou_se_leve(connexion, horloge, depot):
    for _ in range(5):
        assert connexion.connecte("fondateur", "mauvais", "000000", "1.2.3.4")[0] is Issue.REFUSEE
    # Même juste, la tentative est refusée tant que le verrou tient.
    assert connexion.connecte("fondateur", "phrase de passe longue", code(horloge), "1.2.3.9")[0] is Issue.VERROUILLEE
    assert depot.entrees[-1].resultat == "verrouillée"
    # Un autre réseau n'est pas concerné.
    assert connexion.connecte("fondateur", "phrase de passe longue", code(horloge), "5.6.7.8")[0] is Issue.ACCEPTEE
    horloge.avance(minutes=16)
    assert connexion.connecte("fondateur", "phrase de passe longue", code(horloge), "1.2.3.4")[0] is Issue.ACCEPTEE


def test_un_verrou_global_arrete_qui_change_d_adresse(connexion, horloge, depot):
    for i in range(20):
        connexion.connecte("fondateur", "mauvais", "000000", f"10.{i}.0.1")
    assert depot.echecs(cle_compte(Role.ADMIN), horloge() - timedelta(hours=1)) == 20
    assert connexion.connecte("fondateur", "phrase de passe longue", code(horloge), "99.0.0.1")[0] is Issue.VERROUILLEE


def test_une_connexion_reussie_efface_les_echecs_du_reseau(connexion, horloge, depot):
    connexion.connecte("fondateur", "mauvais", "000000", "1.2.3.4")
    connexion.connecte("fondateur", "phrase de passe longue", code(horloge), "1.2.3.4")
    assert depot.echecs("1.2.3.0/24", horloge() - timedelta(hours=1)) == 0


def test_le_journal_se_relit(connexion, depot):
    connexion.trace("export CSV", "1 demande(s)", "1.2.3.4")
    assert connexion.journal()[0].evenement == "export CSV"


# --- application : deux comptes ----------------------------------------------------

@pytest.fixture
def deux(horloge, depot):
    return ServiceConnexion([Compte(Role.ADMIN, "fondateur", VerificateurArgon2(HACHE), OtpPyotp(SECRET)),
                             Compte(Role.REDACTION, "plume", VerificateurArgon2(HACHE2), OtpPyotp(SECRET2))],
                            depot, horloge)


def code2(horloge, decalage=0):
    return OtpPyotp(SECRET2).code_au_pas(int(horloge().timestamp()) // 30 + decalage)


def test_seul_le_role_admin_voit_les_devis():
    assert Role.ADMIN.voit_les_devis
    assert not Role.REDACTION.voit_les_devis


def test_chaque_compte_se_connecte_avec_ses_trois_elements_et_recoit_son_role(deux, horloge, depot):
    assert deux.connecte("fondateur", "phrase de passe longue", code(horloge), "1.2.3.4") == (Issue.ACCEPTEE, Role.ADMIN)
    assert deux.connecte("plume", "autre phrase de passe", code2(horloge), "5.6.7.8") == (Issue.ACCEPTEE, Role.REDACTION)
    assert [e.compte for e in depot.entrees] == ["admin", "redaction"]


def test_le_mot_de_passe_d_un_compte_avec_l_identifiant_de_l_autre_est_refuse(deux, horloge, depot):
    assert deux.connecte("plume", "phrase de passe longue", code2(horloge), "1.2.3.4") == (Issue.REFUSEE, None)
    assert deux.connecte("fondateur", "autre phrase de passe", code(horloge), "1.2.3.4") == (Issue.REFUSEE, None)
    # Le code juste du compte n'a pas été brûlé par ces tentatives.
    assert depot.pas_par_compte == {}


def test_le_code_d_un_compte_ne_sert_pas_a_l_autre(deux, horloge):
    assert deux.connecte("plume", "autre phrase de passe", code(horloge), "1.2.3.4")[0] is Issue.REFUSEE


def test_les_deux_comptes_se_connectent_dans_les_memes_trente_secondes(deux, horloge):
    assert deux.connecte("fondateur", "phrase de passe longue", code(horloge), "1.2.3.4")[0] is Issue.ACCEPTEE
    assert deux.connecte("plume", "autre phrase de passe", code2(horloge), "1.2.3.4")[0] is Issue.ACCEPTEE


def test_un_code_ne_sert_qu_une_fois_par_compte(deux, horloge):
    valeur = code2(horloge)
    assert deux.connecte("plume", "autre phrase de passe", valeur, "1.2.3.4")[0] is Issue.ACCEPTEE
    assert deux.connecte("plume", "autre phrase de passe", valeur, "1.2.3.4")[0] is Issue.REFUSEE


def test_vingt_echecs_sur_redaction_ne_verrouillent_pas_admin(deux, horloge, depot):
    for i in range(20):
        assert deux.connecte("plume", "mauvais", "000000", f"10.{i}.0.1")[0] is Issue.REFUSEE
    assert deux.connecte("plume", "autre phrase de passe", code2(horloge), "99.0.0.1")[0] is Issue.VERROUILLEE
    assert deux.connecte("fondateur", "phrase de passe longue", code(horloge), "99.0.0.2") == (Issue.ACCEPTEE, Role.ADMIN)


def test_un_identifiant_inconnu_fait_verifier_une_fois_le_mot_de_passe_et_se_journalise_inconnu(horloge, depot):
    class Espion:
        appels = 0

        def verifie(self, mot_de_passe):
            Espion.appels += 1
            return True

    service = ServiceConnexion([Compte(Role.ADMIN, "fondateur", Espion(), OtpPyotp(SECRET)),
                                Compte(Role.REDACTION, "plume", Espion(), OtpPyotp(SECRET2))], depot, horloge)
    # Même avec le mot de passe et le code du premier compte : l'identifiant est faux.
    assert service.connecte("quelquun", "x", code(horloge), "1.2.3.4") == (Issue.REFUSEE, None)
    assert Espion.appels == 1
    assert depot.entrees[-1].compte == "inconnu"
    assert depot.pas_par_compte == {}
    assert depot.echecs(cle_compte(None, "quelquun"), horloge() - timedelta(hours=1)) == 1


def _issues_apres_echecs(service, identifiant, nombre=25):
    return [service.connecte(identifiant, "mauvais", "000000", f"10.{i}.0.1")[0] for i in range(nombre)]


def test_un_identifiant_reel_et_un_inconnu_repondent_pareil_a_chaque_echec(horloge):
    reel = ServiceConnexion([Compte(Role.ADMIN, "fondateur", VerificateurArgon2(HACHE), OtpPyotp(SECRET))],
                            DepotSecuriteMemoire(), horloge)
    inconnu = ServiceConnexion([Compte(Role.ADMIN, "fondateur", VerificateurArgon2(HACHE), OtpPyotp(SECRET))],
                               DepotSecuriteMemoire(), horloge)
    suite = _issues_apres_echecs(reel, "fondateur")
    assert suite == _issues_apres_echecs(inconnu, "inexistant")
    assert suite[19] is Issue.REFUSEE and suite[20] is Issue.VERROUILLEE


def test_des_echecs_sur_d_autres_inconnus_ne_distinguent_ni_un_reel_ni_un_nouvel_inconnu(deux, horloge):
    for i in range(20):
        deux.connecte(f"autre{i}", "mauvais", "000000", f"10.{i}.0.1")
    assert deux.connecte("fondateur", "mauvais", "000000", "99.0.0.1")[0] is Issue.REFUSEE
    assert deux.connecte("nouveau", "mauvais", "000000", "99.0.0.2")[0] is Issue.REFUSEE


def test_l_identifiant_soumis_n_apparait_jamais_en_clair_dans_les_cles(deux, depot):
    deux.connecte("secret-identifiant", "mauvais", "000000", "1.2.3.4")
    cles = [c for c, _ in depot.echecs_notes]
    assert not any("secret-identifiant" in c for c in cles)
    assert cle_compte(None, "x") == "compte:" + hashlib.sha256(b"x").hexdigest()


def test_le_verrou_par_reseau_reste_commun_aux_deux_comptes(deux, horloge):
    for _ in range(5):
        deux.connecte("plume", "mauvais", "000000", "1.2.3.4")
    assert deux.connecte("fondateur", "phrase de passe longue", code(horloge), "1.2.3.9")[0] is Issue.VERROUILLEE


def test_deux_verificateurs_argon2_partagent_le_meme_verrou():
    assert VerificateurArgon2(HACHE)._verrou is VerificateurArgon2(HACHE2)._verrou


def test_une_liste_de_comptes_vide_est_refusee(horloge, depot):
    with pytest.raises(ValueError):
        ServiceConnexion([], depot, horloge)


def test_deux_comptes_de_meme_identifiant_sont_refuses(horloge, depot):
    with pytest.raises(ValueError):
        ServiceConnexion([Compte(Role.ADMIN, "meme", VerificateurArgon2(HACHE), OtpPyotp(SECRET)),
                          Compte(Role.REDACTION, "meme", VerificateurArgon2(HACHE2), OtpPyotp(SECRET2))],
                         depot, horloge)


def test_une_session_porte_le_role_du_compte(horloge):
    s = sessions(horloge)
    assert s.ouvre(None, Role.REDACTION).role is Role.REDACTION
    assert s.anonyme().role is None


# --- application : sessions ------------------------------------------------------

def sessions(horloge):
    return Sessions(horloge, inactivite=timedelta(minutes=15), duree_max=timedelta(hours=4))


def test_une_session_ouverte_change_d_identifiant(horloge):
    s = sessions(horloge)
    anonyme = s.anonyme()
    ouverte = s.ouvre(anonyme.identifiant, Role.ADMIN)
    assert ouverte.identifiant != anonyme.identifiant
    assert s.trouve(anonyme.identifiant, authentifiee=False) is None
    assert s.trouve(ouverte.identifiant, authentifiee=True) is ouverte


def test_une_session_anonyme_n_ouvre_pas_l_administration(horloge):
    s = sessions(horloge)
    anonyme = s.anonyme()
    assert s.trouve(anonyme.identifiant, authentifiee=True) is None
    assert s.trouve(None, authentifiee=True) is None
    assert s.trouve("inconnu", authentifiee=True) is None


def test_une_session_expire_et_disparait(horloge):
    s = sessions(horloge)
    ouverte = s.ouvre(None, Role.ADMIN)
    horloge.avance(minutes=14)
    assert s.trouve(ouverte.identifiant, authentifiee=True)
    horloge.avance(minutes=16)
    assert s.trouve(ouverte.identifiant, authentifiee=True) is None


def test_la_duree_maximale_tient_meme_avec_de_l_activite(horloge):
    s = sessions(horloge)
    ouverte = s.ouvre(None, Role.ADMIN)
    for _ in range(18):
        horloge.avance(minutes=14)
        s.trouve(ouverte.identifiant, authentifiee=True)
    assert s.trouve(ouverte.identifiant, authentifiee=True) is None


def test_fermer_une_session_l_invalide(horloge):
    s = sessions(horloge)
    ouverte = s.ouvre(None, Role.ADMIN)
    s.ferme(ouverte.identifiant)
    s.ferme(None)
    assert s.trouve(ouverte.identifiant, authentifiee=True) is None


def test_les_sessions_anonymes_sont_bornees_et_les_expirees_menagees(horloge):
    s = sessions(horloge)
    premiere = s.anonyme()
    for _ in range(Sessions.MAX_ANONYMES + 10):
        s.anonyme()
    assert s.trouve(premiere.identifiant, authentifiee=False) is None
    assert len(s._sessions) <= Sessions.MAX_ANONYMES
    ouverte = s.ouvre(None, Role.ADMIN)
    horloge.avance(minutes=11)
    s.anonyme()
    assert len([x for x in s._sessions.values() if not x.authentifiee]) == 1
    assert s.trouve(ouverte.identifiant, authentifiee=True) is ouverte


# --- adaptateurs -------------------------------------------------------------------

def test_argon2_accepte_le_bon_mot_de_passe_et_rien_d_autre():
    v = VerificateurArgon2(HACHE)
    assert v.verifie("phrase de passe longue")
    assert not v.verifie("phrase de passe longuE")
    assert not VerificateurArgon2("pas une empreinte").verifie("x")


def _places_libres():
    """Combien de vérifications le plafond admettrait encore : on prend les places, on les rend."""
    prises = 0
    while VerificateurArgon2._admission.acquire(blocking=False):
        prises += 1
    for _ in range(prises):
        VerificateurArgon2._admission.release()
    return prises


def test_au_dela_de_quatre_verifications_en_attente_le_depot_est_dit_indisponible():
    assert _places_libres() == 4
    prises = [VerificateurArgon2._admission.acquire(blocking=False) for _ in range(4)]
    try:
        assert all(prises)
        with pytest.raises(DepotIndisponible):
            VerificateurArgon2(HACHE).verifie("phrase de passe longue")
    finally:
        for _ in range(4):
            VerificateurArgon2._admission.release()
    assert _places_libres() == 4


def test_la_place_est_rendue_apres_un_succes_un_refus_et_une_exception(monkeypatch):
    v = VerificateurArgon2(HACHE)
    assert v.verifie("phrase de passe longue")
    assert _places_libres() == 4
    assert not v.verifie("mauvais")
    assert _places_libres() == 4

    class Hacheur:
        def verify(self, *_):
            raise RuntimeError("panne imprévue")

    monkeypatch.setattr(v, "_hacheur", Hacheur())
    with pytest.raises(RuntimeError):
        v.verifie("x")
    assert _places_libres() == 4


def test_le_totp_suit_la_rfc_6238():
    assert OtpPyotp(SECRET).code_au_pas(1000) == pyotp.TOTP(SECRET).at(30_000)


@pytest.mark.parametrize("secret, valide", [
    (SECRET, True), ("JBSWY3DPEHPK3PXP", False), ("pas du base32 !", False), ("", False),
])
def test_un_secret_totp_trop_court_ou_illisible_est_refuse(secret, valide):
    assert secret_otp_valide(secret) is valide


def test_le_compte_se_lit_dans_l_environnement_ou_reste_ferme(monkeypatch):
    monkeypatch.setenv("SITE_ADMIN_IDENTIFIANT", "fondateur")
    monkeypatch.setenv("SITE_ADMIN_HACHE", HACHE)
    monkeypatch.setenv("SITE_ADMIN_TOTP", SECRET.lower())
    reglages = ReglagesAdmin.depuis_environnement()
    assert reglages == ReglagesAdmin("fondateur", HACHE, SECRET)
    monkeypatch.setenv("SITE_REDACTION_IDENTIFIANT", "plume")
    monkeypatch.setenv("SITE_REDACTION_HACHE", HACHE2)
    monkeypatch.setenv("SITE_REDACTION_TOTP", SECRET2)
    assert ReglagesAdmin.depuis_environnement("SITE_REDACTION") == ReglagesAdmin("plume", HACHE2, SECRET2)
    monkeypatch.delenv("SITE_REDACTION_HACHE")
    assert ReglagesAdmin.depuis_environnement("SITE_REDACTION") is None
    monkeypatch.setenv("SITE_ADMIN_HACHE", "$argon2i$v=19$...")
    assert ReglagesAdmin.depuis_environnement() is None
    monkeypatch.setenv("SITE_ADMIN_HACHE", HACHE)
    monkeypatch.setenv("SITE_ADMIN_TOTP", "JBSWY3DPEHPK3PXP")
    assert ReglagesAdmin.depuis_environnement() is None
    monkeypatch.delenv("SITE_ADMIN_IDENTIFIANT")
    monkeypatch.setenv("SITE_ADMIN_TOTP", SECRET)
    assert ReglagesAdmin.depuis_environnement() is None
