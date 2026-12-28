"""La page d'administration, de bout en bout : connexion à deux facteurs, sessions,
CSRF, en-têtes, liste, fiche, suivi, export, journal, échappement."""

import re
from datetime import timedelta

import pytest
from fastapi.testclient import TestClient

from app.admin.application import Compte, Issue, ServiceConnexion, Sessions
from app.admin.domaine import Role
from app.admin.infrastructure import OtpPyotp, VerificateurArgon2
from app.admin.web import COOKIE, PREFIXE
from app.api import Administration, construis, depuis_environnement
from app.articles.application import ServiceArticles
from app.articles.assainissement import assainis
from app.debit import Debit, DebitGlobal
from app.devis.application import ServiceDevis
from app.devis.domaine import DemandeDevis, IssueAlerte
from tests.faux import DEVIS, DepotArticlesMemoire, DepotDevisMemoire, DepotSecuriteMemoire, HorlogeUtc
from tests.test_admin_regles import HACHE, HACHE2, SECRET, SECRET2

MOT_DE_PASSE = "phrase de passe longue"


class Banc:
    def __init__(self, stats="https://stats.qualitos.openlabconsulting.com", redaction=False):
        self.horloge = HorlogeUtc()
        self.depot = DepotDevisMemoire()
        self.securite = DepotSecuriteMemoire()
        self.devis = ServiceDevis(self.depot, Espion(), self.horloge, None)
        comptes = [Compte(Role.ADMIN, "fondateur", VerificateurArgon2(HACHE), OtpPyotp(SECRET))]
        if redaction:
            comptes.append(Compte(Role.REDACTION, "plume", VerificateurArgon2(HACHE2), OtpPyotp(SECRET2)))
        connexion = ServiceConnexion(comptes, self.securite, self.horloge)
        self.depot_articles = DepotArticlesMemoire()
        self.articles = ServiceArticles(self.depot_articles, self.horloge, assainis)
        self.sessions = Sessions(self.horloge, inactivite=timedelta(minutes=15), duree_max=timedelta(hours=4))
        self.app = construis(expediteur=Espion(), debit=Debit(100, 3600), global_=DebitGlobal(100, 3600),
                             devis=self.devis, admin=Administration(connexion, self.sessions, stats),
                             articles=self.articles)
        self.client = TestClient(self.app, base_url="https://testserver", follow_redirects=False)

    def code(self, decalage=0):
        return OtpPyotp(SECRET).code_au_pas(int(self.horloge().timestamp()) // 30 + decalage)

    def csrf(self, reponse):
        return re.search(r'name="csrf" value="([^"]+)"', reponse.text).group(1)

    def tente(self, mot_de_passe=MOT_DE_PASSE, code=None, identifiant="fondateur", csrf=None):
        page = self.client.get(f"{PREFIXE}/connexion")
        return self.client.post(f"{PREFIXE}/connexion", data={
            "csrf": self.csrf(page) if csrf is None else csrf, "identifiant": identifiant,
            "mot_de_passe": mot_de_passe, "code": self.code() if code is None else code})

    def connecte(self):
        r = self.tente()
        assert r.status_code == 303, r.text
        return self.csrf(self.client.get(f"{PREFIXE}/"))

    def connecte_redaction(self):
        page = self.client.get(f"{PREFIXE}/connexion")
        r = self.client.post(f"{PREFIXE}/connexion", data={
            "csrf": self.csrf(page), "identifiant": "plume", "mot_de_passe": "autre phrase de passe",
            "code": OtpPyotp(SECRET2).code_au_pas(int(self.horloge().timestamp()) // 30)})
        assert r.status_code == 303, r.text
        return r

    def depose(self, **modifs):
        return self.devis.recois(DemandeDevis.depuis({**DEVIS, **modifs}))


class Espion:
    def envoie(self, demande):
        pass


@pytest.fixture
def banc():
    return Banc()


def test_sans_session_la_liste_renvoie_vers_la_connexion(banc):
    r = banc.client.get(f"{PREFIXE}/")
    assert r.status_code == 303
    assert r.headers["location"] == f"{PREFIXE}/connexion"
    assert r.headers["cache-control"] == "no-store"


@pytest.mark.parametrize("chemin", ["/", "/journal", "/export.csv", "/demandes/x"])
def test_aucune_page_n_est_servie_sans_session(banc, chemin):
    assert banc.client.get(f"{PREFIXE}{chemin}").status_code == 303


@pytest.mark.parametrize("chemin", ["/deconnexion", "/demandes/x"])
def test_aucune_modification_sans_session(banc, chemin):
    assert banc.client.post(f"{PREFIXE}{chemin}", data={"csrf": "x"}).status_code == 401


def test_la_page_de_connexion_porte_les_entetes_de_protection(banc):
    r = banc.client.get(f"{PREFIXE}/connexion")
    assert r.status_code == 200
    assert r.headers["x-robots-tag"] == "noindex, nofollow"
    assert r.headers["x-frame-options"] == "DENY"
    assert r.headers["cache-control"] == "no-store"
    assert "default-src 'none'" in r.headers["content-security-policy"]
    assert '<meta name="robots" content="noindex, nofollow">' in r.text
    assert "<script" not in r.text and "style=" not in r.text
    cookie = r.headers["set-cookie"]
    assert cookie.startswith(f"{COOKIE}=")
    for attribut in ("HttpOnly", "Secure", "SameSite=strict", "Path=/"):
        assert attribut.lower() in cookie.lower()
    assert "domain=" not in cookie.lower()


def test_les_deux_facteurs_ouvrent_une_session_neuve(banc):
    page = banc.client.get(f"{PREFIXE}/connexion")
    anonyme = page.cookies.get(COOKIE)
    r = banc.client.post(f"{PREFIXE}/connexion", data={
        "csrf": banc.csrf(page), "identifiant": "fondateur", "mot_de_passe": MOT_DE_PASSE, "code": banc.code()})
    assert r.status_code == 303
    assert r.headers["location"] == f"{PREFIXE}/"
    assert banc.client.cookies.get(COOKIE) != anonyme
    assert banc.client.get(f"{PREFIXE}/").status_code == 200
    # Revenir sur la page de connexion, connecté, renvoie vers la liste.
    assert banc.client.get(f"{PREFIXE}/connexion").status_code == 303


def test_mot_de_passe_juste_sans_code_est_refuse(banc):
    r = banc.tente(code="")
    assert r.status_code == 401
    assert "Identifiant, mot de passe ou code incorrect." in r.text
    assert banc.client.get(f"{PREFIXE}/").status_code == 303


def test_un_code_faux_est_refuse_avec_le_meme_message(banc):
    r = banc.tente(code="000000")
    assert r.status_code == 401
    assert "Identifiant, mot de passe ou code incorrect." in r.text


def test_un_mot_de_passe_faux_est_refuse_avec_le_meme_message(banc):
    r = banc.tente(mot_de_passe="faux")
    assert r.status_code == 401
    assert "Identifiant, mot de passe ou code incorrect." in r.text


def test_un_code_rejoue_est_refuse(banc):
    code = banc.code()
    assert banc.tente(code=code).status_code == 303
    banc.client.cookies.clear()
    assert banc.tente(code=code).status_code == 401


def test_les_echecs_repetes_verrouillent(banc):
    for _ in range(5):
        assert banc.tente(mot_de_passe="faux").status_code == 401
    r = banc.tente()
    assert r.status_code == 429
    assert "Trop de tentatives" in r.text
    banc.horloge.avance(minutes=16)
    assert banc.tente().status_code == 303


def test_une_connexion_sans_jeton_csrf_est_refusee(banc):
    assert banc.tente(csrf="faux").status_code == 403
    banc.client.cookies.clear()
    r = banc.client.post(f"{PREFIXE}/connexion", data={"csrf": "x", "identifiant": "fondateur",
                                                        "mot_de_passe": MOT_DE_PASSE, "code": banc.code()})
    assert r.status_code == 403


def test_un_formulaire_trop_gros_ou_illisible_est_refuse(banc):
    page = banc.client.get(f"{PREFIXE}/connexion")
    assert banc.client.post(f"{PREFIXE}/connexion", content=b"a=" + b"x" * 9000).status_code == 403
    champs = "&".join(f"c{i}=1" for i in range(20)) + f"&csrf={banc.csrf(page)}"
    assert banc.client.post(f"{PREFIXE}/connexion", content=champs.encode()).status_code == 403
    assert banc.client.post(f"{PREFIXE}/connexion", content=b"\xff\xfe").status_code == 403


def test_chaque_tentative_est_journalisee_avec_une_adresse_tronquee(banc):
    banc.tente(mot_de_passe="faux")
    banc.tente()
    resultats = [(e.evenement, e.resultat) for e in banc.securite.entrees]
    assert resultats == [("connexion", "refusée"), ("connexion", "acceptée")]
    assert all(e.adresse == "inconnue" or "/" in e.adresse for e in banc.securite.entrees)


def test_la_session_expire_apres_inactivite(banc):
    banc.connecte()
    banc.horloge.avance(minutes=16)
    assert banc.client.get(f"{PREFIXE}/").status_code == 303


def test_la_deconnexion_invalide_la_session_cote_serveur(banc):
    csrf = banc.connecte()
    cookie = banc.client.cookies.get(COOKIE)
    assert banc.client.post(f"{PREFIXE}/deconnexion", data={"csrf": "faux"}).status_code == 403
    r = banc.client.post(f"{PREFIXE}/deconnexion", data={"csrf": csrf})
    assert r.status_code == 303
    # Le cookie rejoué après déconnexion n'ouvre plus rien.
    banc.client.cookies.set(COOKIE, cookie)
    assert banc.client.get(f"{PREFIXE}/").status_code == 303
    assert (banc.securite.entrees[-1].evenement, banc.securite.entrees[-1].compte) == ("déconnexion", "admin")


def test_la_deconnexion_tient_meme_si_le_journal_tombe(banc):
    csrf = banc.connecte()
    banc.securite.panne = True
    assert banc.client.post(f"{PREFIXE}/deconnexion", data={"csrf": csrf}).status_code == 303


def test_la_liste_montre_les_demandes_et_le_lien_vers_l_audience(banc):
    banc.depose(organisation="Fonderie du Nord")
    banc.connecte()
    r = banc.client.get(f"{PREFIXE}/")
    assert "Fonderie du Nord" in r.text
    assert 'href="https://stats.qualitos.openlabconsulting.com"' in r.text
    assert "1 demande(s)" in r.text


def test_les_filtres_s_appliquent(banc):
    banc.depose(organisation="Alpha", offre="site")
    banc.depose(organisation="Beta", offre="groupe")
    banc.connecte()
    r = banc.client.get(f"{PREFIXE}/", params={"offre": "groupe", "statut": "", "du": "2000-01-01", "au": ""})
    assert "Beta" in r.text and "Alpha" not in r.text
    r = banc.client.get(f"{PREFIXE}/", params={"statut": "clos"})
    assert "Aucune demande" in r.text


def test_une_saisie_hostile_est_echappee_partout(banc):
    # Le domaine refuse le balisage ; une donnée déjà en base (import, version
    # antérieure) doit pourtant rester inoffensive à l'affichage.
    identifiant = banc.depose()
    dossier = banc.depot.dossiers[identifiant]
    hostile = DemandeDevis.relue({**dossier.demande.en_dict(), "organisation": '<img src=x onerror=alert(1)>'})
    banc.depot.dossiers[identifiant] = type(dossier)(identifiant, dossier.recue_le, "nouveau",
                                                     '"><script>x</script>', hostile)
    banc.connecte()
    for chemin in ("/", f"/demandes/{identifiant}"):
        texte = banc.client.get(f"{PREFIXE}{chemin}").text
        assert "<img src=x" not in texte and "<script>" not in texte
        assert "&lt;img src=x onerror=alert(1)&gt;" in texte


def test_la_fiche_montre_toutes_les_reponses(banc):
    identifiant = banc.depose(commentaire="Voir https://fonderie.fr pour nos sites")
    banc.connecte()
    r = banc.client.get(f"{PREFIXE}/demandes/{identifiant}")
    assert r.status_code == 200
    for attendu in ("ISO 9001, ISO 14001", "50 à 249 personnes", "Offre Industrie", "À vérifier"):
        assert attendu in r.text
    assert banc.client.get(f"{PREFIXE}/demandes/inconnue").status_code == 404


def test_le_suivi_exige_le_jeton_csrf(banc):
    identifiant = banc.depose()
    banc.connecte()
    r = banc.client.post(f"{PREFIXE}/demandes/{identifiant}", data={"statut": "clos", "note": "x"})
    assert r.status_code == 403
    assert banc.depot.dossiers[identifiant].statut == "nouveau"


def test_le_suivi_modifie_et_se_journalise(banc):
    identifiant = banc.depose()
    csrf = banc.connecte()
    r = banc.client.post(f"{PREFIXE}/demandes/{identifiant}",
                         data={"csrf": csrf, "statut": "proforma", "note": "envoyée\r\nle 15"})
    assert r.status_code == 303
    dossier = banc.depot.dossiers[identifiant]
    assert (dossier.statut, dossier.note) == ("proforma", "envoyée\nle 15")
    derniere = banc.securite.entrees[-1]
    assert (derniere.evenement, derniere.resultat, derniere.objet) == ("suivi de demande", "proforma", identifiant)
    assert derniere.compte == "admin"


def test_un_statut_inconnu_ou_une_demande_absente_sont_refuses(banc):
    identifiant = banc.depose()
    csrf = banc.connecte()
    assert banc.client.post(f"{PREFIXE}/demandes/{identifiant}",
                            data={"csrf": csrf, "statut": "perdu", "note": ""}).status_code == 422
    assert banc.client.post(f"{PREFIXE}/demandes/inconnue",
                            data={"csrf": csrf, "statut": "clos", "note": ""}).status_code == 404


def test_l_export_csv_est_un_fichier_neutralise_et_journalise(banc):
    banc.depose(organisation="=1+1")
    banc.connecte()
    r = banc.client.get(f"{PREFIXE}/export.csv")
    assert r.status_code == 200
    assert r.headers["content-type"].startswith("text/csv")
    assert "attachment" in r.headers["content-disposition"]
    assert r.headers["cache-control"] == "no-store"
    assert ";'=1+1;" in r.text
    assert banc.securite.entrees[-1].resultat == "1 demande(s)"
    assert banc.securite.entrees[-1].compte == "admin"


def test_le_journal_s_affiche(banc):
    banc.connecte()
    r = banc.client.get(f"{PREFIXE}/journal")
    assert "connexion" in r.text and "acceptée" in r.text


def test_la_feuille_de_style_est_servie_par_le_service(banc):
    r = banc.client.get(f"{PREFIXE}/admin.css")
    assert r.status_code == 200
    assert r.headers["content-type"].startswith("text/css")


def test_une_base_en_panne_donne_une_page_503(banc):
    banc.connecte()
    banc.depot.panne = True
    for chemin in ("/", "/demandes/x", "/export.csv"):
        assert banc.client.get(f"{PREFIXE}{chemin}").status_code == 503
    banc.securite.panne = True
    assert banc.client.get(f"{PREFIXE}/journal").status_code == 503
    page = banc.client.get(f"{PREFIXE}/connexion")
    assert page.status_code == 303  # toujours connecté


def test_une_base_en_panne_a_la_connexion_donne_une_page_503(banc):
    banc.securite.panne = True
    assert banc.tente().status_code == 503


def test_une_file_d_argon2_pleine_donne_la_page_503_de_la_connexion(banc):
    from app.admin.infrastructure import VerificateurArgon2
    prises = [VerificateurArgon2._admission.acquire(blocking=False) for _ in range(4)]
    try:
        assert banc.tente().status_code == 503
    finally:
        for _ in range(sum(prises)):
            VerificateurArgon2._admission.release()
    assert banc.tente().status_code == 303


def test_une_base_en_panne_au_suivi_donne_une_page_503(banc):
    identifiant = banc.depose()
    csrf = banc.connecte()
    banc.depot.panne = True
    r = banc.client.post(f"{PREFIXE}/demandes/{identifiant}", data={"csrf": csrf, "statut": "clos", "note": ""})
    assert r.status_code == 503


def test_sans_lien_d_audience_la_navigation_n_en_montre_pas():
    banc = Banc(stats="")
    banc.connecte()
    assert "Umami" not in banc.client.get(f"{PREFIXE}/").text


def test_l_environnement_assemble_le_devis_et_l_administration(monkeypatch):
    for nom, valeur in {"SITE_PG_HOTE": "h", "SITE_PG_BASE": "b", "SITE_PG_UTILISATEUR": "u",
                        "SITE_PG_MOT_DE_PASSE": "m", "SITE_ADMIN_IDENTIFIANT": "fondateur",
                        "SITE_ADMIN_HACHE": HACHE, "SITE_ADMIN_TOTP": SECRET,
                        "SITE_STATS_URL": "http://non-chiffre", "DEVIS_CONSERVATION_JOURS": "90"}.items():
        monkeypatch.setenv(nom, valeur)
    devis, admin, articles = depuis_environnement(Espion())
    assert devis is not None and admin is not None and articles is not None
    assert admin.stats == ""
    monkeypatch.delenv("SITE_ADMIN_TOTP")
    monkeypatch.setenv("DEVIS_CONSERVATION_JOURS", "")
    devis, admin, articles = depuis_environnement(Espion())
    # Les pages publiques des articles ne dépendent que de la base.
    assert devis is not None and admin is None and articles is not None


# --- l'issue du courriel d'alerte ---------------------------------------------

def test_la_liste_et_la_fiche_montrent_l_envoi_de_l_alerte(banc):
    identifiant = banc.depose()
    banc.connecte()
    liste = banc.client.get(f"{PREFIXE}/").text
    assert "Courriel d’alerte" in liste
    assert '<span class="issue issue-envoyee">Envoyée</span>' in liste
    assert '<tr class="echec">' not in liste
    fiche = banc.client.get(f"{PREFIXE}/demandes/{identifiant}").text
    assert "Courriel d’alerte : envoyé le 15/12/2026 10:00 UTC." in fiche


def test_une_alerte_en_echec_se_voit_au_premier_coup_d_oeil(banc):
    identifiant = banc.depose(organisation="Alpha")
    banc.depose(organisation="Beta")
    banc.depot.note_alerte(identifiant, IssueAlerte.echec(banc.horloge(), "SMTPServerDisconnected"))
    banc.connecte()
    liste = banc.client.get(f"{PREFIXE}/").text
    assert liste.count('<tr class="echec">') == 1
    assert '<span class="issue issue-echec">En échec</span>' in liste
    fiche = banc.client.get(f"{PREFIXE}/demandes/{identifiant}").text
    assert '<div class="alerte"><p>Courriel d’alerte non parti (le 15/12/2026 10:00 UTC) : ' \
           "SMTPServerDisconnected.</p>" in fiche
    assert "n’a pas été prévenue" in fiche


def test_une_demande_anterieure_au_suivi_de_l_envoi_est_dite_inconnue(banc):
    identifiant = banc.depose()
    dossier = banc.depot.dossiers[identifiant]
    banc.depot.dossiers[identifiant] = type(dossier)(identifiant, dossier.recue_le, "nouveau", "",
                                                     dossier.demande)
    banc.connecte()
    liste = banc.client.get(f"{PREFIXE}/").text
    assert '<span class="issue issue-inconnue">Inconnue</span>' in liste
    fiche = banc.client.get(f"{PREFIXE}/demandes/{identifiant}").text
    assert "Courriel d’alerte : issue inconnue (non enregistrée)." in fiche
    assert "envoyé le" not in fiche and "non parti" not in fiche


def test_une_raison_d_echec_hostile_est_echappee(banc):
    identifiant = banc.depose()
    banc.depot.note_alerte(identifiant, IssueAlerte("echec", banc.horloge(), "<script>x</script>"))
    banc.connecte()
    fiche = banc.client.get(f"{PREFIXE}/demandes/{identifiant}").text
    assert "<script>" not in fiche and "&lt;script&gt;x&lt;/script&gt;" in fiche


def test_la_feuille_de_style_porte_les_marques_d_issue(banc):
    banc.connecte()
    feuille = banc.client.get(f"{PREFIXE}/admin.css").text
    for classe in (".issue-envoyee", ".issue-echec", ".issue-inconnue", "tr.echec"):
        assert classe in feuille


# --- le compte de rédaction -------------------------------------------------------

@pytest.fixture
def banc2():
    return Banc(redaction=True)


def test_la_redaction_arrive_sur_la_page_articles_et_l_admin_sur_la_liste(banc2):
    r = banc2.connecte_redaction()
    assert r.headers["location"] == f"{PREFIXE}/articles"
    page = banc2.client.get(f"{PREFIXE}/articles")
    assert page.status_code == 200 and "<h1>Articles</h1>" in page.text
    # Déjà connectée, la page de connexion la renvoie chez elle.
    assert banc2.client.get(f"{PREFIXE}/connexion").headers["location"] == f"{PREFIXE}/articles"
    admin = Banc(redaction=True)
    assert admin.tente().headers["location"] == f"{PREFIXE}/"


def test_la_page_articles_exige_une_session(banc2):
    assert banc2.client.get(f"{PREFIXE}/articles").status_code == 303


@pytest.mark.parametrize("chemin", ["/", "/demandes/x", "/export.csv", "/journal"])
def test_la_redaction_n_ouvre_aucune_page_des_devis(banc2, chemin):
    banc2.connecte_redaction()
    # Bases en panne : un 403 prouve qu'aucune lecture n'a eu lieu.
    banc2.depot.panne = True
    banc2.securite.panne = True
    r = banc2.client.get(f"{PREFIXE}{chemin}")
    assert r.status_code == 403
    assert "Accès refusé" in r.text


@pytest.mark.parametrize("csrf", ["faux", None, "bon"])
def test_la_redaction_n_ecrit_pas_sur_les_demandes_et_le_jeton_ne_change_rien(banc2, csrf):
    identifiant = banc2.depose()
    banc2.connecte_redaction()
    avant = len(banc2.securite.entrees)
    donnees = {"statut": "clos", "note": "x"}
    if csrf == "bon":
        donnees["csrf"] = banc2.csrf(banc2.client.get(f"{PREFIXE}/articles"))
    elif csrf:
        donnees["csrf"] = csrf
    banc2.depot.panne = True
    r = banc2.client.post(f"{PREFIXE}/demandes/{identifiant}", data=donnees)
    assert r.status_code == 403 and "Accès refusé" in r.text
    banc2.depot.panne = False
    assert banc2.depot.dossiers[identifiant].statut == "nouveau"
    assert len(banc2.securite.entrees) == avant


def test_sans_session_le_comportement_reste_celui_d_avant(banc2):
    assert banc2.client.get(f"{PREFIXE}/journal").status_code == 303
    assert banc2.client.post(f"{PREFIXE}/demandes/x", data={}).status_code == 401


def test_la_redaction_peut_se_deconnecter(banc2):
    banc2.connecte_redaction()
    csrf = banc2.csrf(banc2.client.get(f"{PREFIXE}/articles"))
    assert banc2.client.post(f"{PREFIXE}/deconnexion", data={"csrf": csrf}).status_code == 303
    assert banc2.securite.entrees[-1].compte == "redaction"


def test_le_menu_de_la_redaction_ne_montre_que_les_articles_et_la_deconnexion(banc2):
    banc2.connecte_redaction()
    nav = re.search(r"<nav.*?</nav>", banc2.client.get(f"{PREFIXE}/articles").text, flags=re.S).group(0)
    assert "Articles" in nav and "Se déconnecter" in nav
    for absent in ("Demandes de devis", "Journal", "Umami"):
        assert absent not in nav


def test_le_menu_de_l_admin_ajoute_les_articles_a_celui_d_avant(banc2):
    banc2.tente()
    nav = re.search(r"<nav.*?</nav>", banc2.client.get(f"{PREFIXE}/").text, flags=re.S).group(0)
    assert "Demandes de devis" in nav and "Journal" in nav and "Umami" in nav
    assert f'<a href="{PREFIXE}/articles">Articles</a>' in nav


def _toutes_les_routes(routes):
    """À plat : un routeur inclus garde les siennes."""
    for route in routes:
        interne = getattr(route, "original_router", None)
        if interne is not None:
            yield from _toutes_les_routes(interne.routes)
        else:
            yield route


def test_la_redaction_est_refusee_sur_toute_route_d_administration_hors_de_sa_liste(banc2):
    """Part des routes réellement montées : une route ajoutée demain sans barrage fait échouer ce test."""
    siennes = {f"{PREFIXE}/connexion", f"{PREFIXE}/deconnexion", f"{PREFIXE}/admin.css"}
    fermees = [(methode, route.path) for route in _toutes_les_routes(banc2.app.routes)
               if route.path.startswith(PREFIXE) and route.path not in siennes
               and not (route.path == f"{PREFIXE}/articles" or route.path.startswith(f"{PREFIXE}/articles/"))
               for methode in route.methods]
    # Le parcours voit bien les routes connues : une liste vide ne prouverait rien.
    assert {("GET", f"{PREFIXE}/"), ("GET", f"{PREFIXE}/export.csv"), ("GET", f"{PREFIXE}/journal"),
            ("POST", f"{PREFIXE}/demandes/{{identifiant}}")} <= set(fermees)
    banc2.connecte_redaction()
    csrf = banc2.csrf(banc2.client.get(f"{PREFIXE}/articles"))
    for methode, chemin in fermees:
        donnees = {"csrf": csrf} if methode == "POST" else None
        r = banc2.client.request(methode, re.sub(r"\{\w+\}", "x", chemin), data=donnees)
        assert r.status_code == 403, (methode, chemin)


def test_le_journal_montre_le_compte_de_chaque_evenement(banc2):
    banc2.connecte_redaction()
    banc2.client.cookies.clear()
    banc2.tente()
    page = banc2.client.get(f"{PREFIXE}/journal").text
    assert '<th scope="col">Compte</th>' in page
    assert "<td>redaction</td>" in page and "<td>admin</td>" in page


# --- l'assemblage depuis l'environnement ------------------------------------------

BASE_ENV = {"SITE_PG_HOTE": "h", "SITE_PG_BASE": "b", "SITE_PG_UTILISATEUR": "u", "SITE_PG_MOT_DE_PASSE": "m",
            "SITE_ADMIN_IDENTIFIANT": "fondateur", "SITE_ADMIN_HACHE": HACHE, "SITE_ADMIN_TOTP": SECRET}
REDACTION_ENV = {"SITE_REDACTION_IDENTIFIANT": "plume", "SITE_REDACTION_HACHE": HACHE2,
                 "SITE_REDACTION_TOTP": SECRET2}


def _assemble(monkeypatch, extra):
    for nom, valeur in {**BASE_ENV, **extra}.items():
        monkeypatch.setenv(nom, valeur)
    monkeypatch.setattr("app.api.DepotSecuritePostgres", lambda base: DepotSecuriteMemoire())
    _, admin, _ = depuis_environnement(Espion())
    assert admin is not None
    return admin


def _connecte(admin, identifiant, mot_de_passe, secret):
    code = OtpPyotp(secret).code_au_pas(int(admin.connexion._horloge().timestamp()) // 30)
    return admin.connexion.connecte(identifiant, mot_de_passe, code, "1.2.3.4")


def test_sans_variables_de_redaction_l_administration_est_celle_d_avant(monkeypatch, caplog):
    admin = _assemble(monkeypatch, {})
    assert _connecte(admin, "plume", "autre phrase de passe", SECRET2)[0] is Issue.REFUSEE
    assert "rédaction" not in caplog.text


def test_avec_les_trois_variables_la_redaction_se_connecte(monkeypatch):
    admin = _assemble(monkeypatch, REDACTION_ENV)
    assert _connecte(admin, "plume", "autre phrase de passe", SECRET2) == (Issue.ACCEPTEE, Role.REDACTION)


def test_des_identifiants_identiques_ferment_la_redaction_et_laissent_l_admin(monkeypatch, caplog):
    admin = _assemble(monkeypatch, {**REDACTION_ENV, "SITE_REDACTION_IDENTIFIANT": "fondateur"})
    assert "rédaction" in caplog.text
    assert _connecte(admin, "fondateur", "autre phrase de passe", SECRET2)[0] is Issue.REFUSEE
    assert _connecte(admin, "fondateur", MOT_DE_PASSE, SECRET) == (Issue.ACCEPTEE, Role.ADMIN)


@pytest.mark.parametrize("manquante", list(REDACTION_ENV))
def test_un_compte_de_redaction_incomplet_est_ferme_avec_un_avertissement(monkeypatch, caplog, manquante):
    admin = _assemble(monkeypatch, {k: v for k, v in REDACTION_ENV.items() if k != manquante})
    assert "rédaction" in caplog.text
    assert _connecte(admin, "plume", "autre phrase de passe", SECRET2)[0] is Issue.REFUSEE
