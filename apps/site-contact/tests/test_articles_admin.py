"""Rédiger, prévisualiser, programmer, publier, corriger, retirer : les pages d'administration des articles."""

import html
import re
from dataclasses import asdict

import pytest

from app.admin.web import PREFIXE
from app.articles.domaine import Etat
from tests.test_admin_web import Banc

RACINE = f"{PREFIXE}/articles"
REDACTION = f"{RACINE}/redaction"
SAISIE = {"titre": "Cinq étapes pour un audit", "adresse": "", "resume": "Un résumé.",
          "auteur": "Waopron COULIBALY", "texte": "Du texte.", "alt": "", "video": ""}
GESTES = ("programmer", "deprogrammer", "retirer", "republier", "supprimer")


class Redaction(Banc):
    """Le banc de l'administration, connecté sous le compte de rédaction."""

    def __init__(self):
        super().__init__(redaction=True)
        self.connecte_redaction()
        self.jeton = self.csrf(self.client.get(RACINE))

    def envoie(self, chemin="", **champs):
        return self.client.post(f"{REDACTION}{chemin}", data={"csrf": self.jeton, **champs})

    def cree(self, **modifs):
        r = self.envoie(**{**SAISIE, **modifs})
        assert r.status_code == 303, r.text
        return r.headers["location"].rsplit("/", 1)[1]

    def article(self, identifiant):
        return self.depot_articles.articles[identifiant]

    def etat(self, identifiant):
        return self.articles.etat(self.article(identifiant))

    def geste(self, identifiant, nom, **champs):
        chemin = f"/{identifiant}/{nom}" if nom else f"/{identifiant}"
        return self.envoie(chemin, version=self.article(identifiant).version, **champs)

    def publie(self, identifiant):
        return self.geste(identifiant, "", suite="publier", **asdict(self.article(identifiant).contenu))

    def evenements(self):
        return [(x.evenement, x.objet, x.compte) for x in self.securite.entrees if "article" in x.evenement]


@pytest.fixture
def banc():
    return Redaction()


def test_le_parcours_complet_d_un_article(banc):
    a = banc.cree()
    assert banc.article(a).contenu.adresse == "cinq-etapes-pour-un-audit"
    assert banc.etat(a) is Etat.BROUILLON
    apercu = banc.geste(a, "apercu", **SAISIE)
    assert apercu.status_code == 200 and "Du texte." in apercu.text and "Aperçu de votre saisie" in apercu.text

    # 15/12/2026 à 11:00 à Paris (10:00 UTC) ; on programme pour 11:30.
    assert banc.geste(a, "programmer", quand="2026-12-15T11:30").status_code == 303
    assert banc.etat(a) is Etat.PROGRAMME
    page = banc.client.get(f"{REDACTION}/{a}").text
    assert "Programmé, 15 décembre 2026 à 11:30 (heure de Paris)" in page
    assert 'value="2026-12-15T11:30"' in page and "Déprogrammer" in page
    assert banc.geste(a, "deprogrammer").status_code == 303 and banc.etat(a) is Etat.BROUILLON
    assert banc.geste(a, "programmer", quand="2026-12-15T11:05").status_code == 303
    publique = "/articles/cinq-etapes-pour-un-audit"
    assert banc.client.get(publique).status_code == 404
    banc.horloge.avance(minutes=5)
    assert banc.client.get(publique).status_code == 200

    page = banc.client.get(f"{REDACTION}/{a}").text
    assert "Retirer du site" in page and "Publier maintenant" not in page and "Supprimer cet article" not in page
    assert re.search(r'<input id="adresse"[^>]* readonly>', page)
    r = banc.geste(a, "", **{**SAISIE, "adresse": "cinq-etapes-pour-un-audit", "titre": "Corrigé"})
    assert r.status_code == 303 and "<h1>Corrigé</h1>" in banc.client.get(publique).text
    assert banc.geste(a, "retirer").status_code == 303
    assert banc.client.get(publique).status_code == 404
    assert "Republier" in banc.client.get(f"{REDACTION}/{a}").text
    assert banc.geste(a, "republier").status_code == 303
    assert banc.client.get(publique).status_code == 200

    assert [x[0] for x in banc.evenements()] == [
        "création d'article", "programmation d'article", "déprogrammation d'article", "programmation d'article",
        "modification d'article", "retrait d'article", "republication d'article"]
    assert {x[1:] for x in banc.evenements()} == {(a, "redaction")}


def test_publier_maintenant_puis_le_journal_ne_dit_ni_titre_ni_texte(banc):
    a = banc.cree()
    assert banc.publie(a).status_code == 303
    assert banc.etat(a) is Etat.PUBLIE
    assert banc.evenements()[-1] == ("publication d'article", a, "redaction")
    trace = " ".join(repr(x) for x in banc.securite.entrees)
    assert "Cinq" not in trace and "Du texte" not in trace


def test_supprimer_demande_une_confirmation(banc):
    a = banc.cree()
    page = banc.client.get(f"{RACINE}/{a}/supprimer")
    assert page.status_code == 200 and "effacés définitivement" in page.text
    assert a in banc.depot_articles.articles
    r = banc.geste(a, "supprimer")
    assert (r.status_code, r.headers["location"]) == (303, RACINE)
    assert a not in banc.depot_articles.articles
    assert banc.evenements()[-1] == ("suppression d'article", a, "redaction")


def test_un_geste_interdit_dans_l_etat_est_refuse_et_dit_pourquoi(banc):
    a = banc.cree()
    r = banc.geste(a, "retirer")
    assert r.status_code == 422 and "Seul un article publié peut être retiré du site." in r.text
    banc.publie(a)
    r = banc.geste(a, "supprimer")
    assert r.status_code == 422 and "on le retire du site" in r.text


def test_la_liste_montre_etat_titre_date_et_auteur(banc):
    assert "Aucun article." in banc.client.get(RACINE).text
    a = banc.cree(titre="<b>Titre</b>", adresse="un")
    banc.cree(titre="", resume="", auteur="", texte="")
    banc.publie(a)
    page = banc.client.get(RACINE).text
    assert "&lt;b&gt;Titre&lt;/b&gt;" in page and "<b>Titre" not in page
    assert "(sans titre)" in page and "Brouillon" in page and "Publié" in page
    assert "15 décembre 2026 à 11:00" in page and "Waopron COULIBALY" in page


def test_l_admin_redige_aussi(banc):
    banc.client.cookies.clear()
    banc.connecte()
    banc.jeton = banc.csrf(banc.client.get(f"{REDACTION}/nouveau"))
    a = banc.cree()
    assert banc.evenements() == [("création d'article", a, "admin")]


def test_sans_session_rien_ne_s_ouvre_ni_ne_s_ecrit(banc):
    a = banc.cree()
    banc.client.cookies.clear()
    for chemin in ("", "/redaction/nouveau", f"/redaction/{a}", f"/{a}/supprimer", f"/redaction/{a}/images/{a}"):
        r = banc.client.get(f"{RACINE}{chemin}")
        assert (r.status_code, r.headers["location"]) == (303, f"{PREFIXE}/connexion"), chemin
    for chemin in ("", "/apercu", f"/{a}", f"/{a}/apercu", f"/{a}/images", *(f"/{a}/{g}" for g in GESTES)):
        assert banc.envoie(chemin, version=1).status_code == 401, chemin
    assert banc.article(a).version == 1


def test_sans_jeton_csrf_rien_ne_s_ecrit(banc):
    a = banc.cree()
    for chemin in ("", f"/{a}", *(f"/{a}/{g}" for g in GESTES)):
        r = banc.client.post(f"{REDACTION}{chemin}", data={**SAISIE, "csrf": "faux", "version": 1, "quand": "2027-01-01T10:00"})
        assert r.status_code == 403, chemin
        assert "Du texte." in r.text
    assert banc.article(a).version == 1 and len(banc.depot_articles.articles) == 1


def test_une_session_expiree_rend_le_texte_assaini_et_dit_que_rien_n_est_enregistre(banc):
    a = banc.cree()
    banc.horloge.avance(minutes=16)
    r = banc.geste(a, "", **{**SAISIE, "texte": "Un long texte <script>x</script>\r\n</textarea>fin"})
    assert r.status_code == 401
    assert "Rien n’a été enregistré." in r.text and "Se reconnecter" in r.text
    assert "Un long texte" in r.text and "fin</div>" in r.text
    assert "<script>" not in r.text
    assert banc.article(a).contenu.texte == "Du texte."


def test_un_conflit_de_version_rend_le_texte_du_second(banc):
    a = banc.cree()
    version = banc.article(a).version
    premier = {**SAISIE, "adresse": "cinq", "texte": "Premier"}
    assert banc.envoie(f"/{a}", version=version, **premier).status_code == 303
    r = banc.envoie(f"/{a}", version=version, **{**premier, "texte": "Second & perdu"})
    assert r.status_code == 409
    assert "Second &amp; perdu" in r.text and "Rien n’a été enregistré." in r.text
    assert f'href="{REDACTION}/{a}"' in r.text
    assert banc.article(a).contenu.texte == "Premier"


def test_un_geste_sur_une_version_depassee_est_un_conflit(banc):
    a = banc.cree()
    assert banc.envoie(f"/{a}/programmer", version=7, quand="2027-01-01T10:00").status_code == 409
    assert banc.etat(a) is Etat.BROUILLON


@pytest.mark.parametrize("version", ["", "abc", "-1", "9" * 40])
def test_une_version_illisible_vaut_un_conflit(banc, version):
    a = banc.cree()
    assert banc.envoie(f"/{a}", **SAISIE, version=version).status_code == 409


def test_une_saisie_invalide_est_conservee_et_l_erreur_reliee_au_champ(banc):
    saisie = {**SAISIE, "adresse": "Pas Valide", "texte": 'Gardé "tel quel"'}
    a = banc.cree()
    for chemin, champs in (("", {}), (f"/{a}", {"version": 1})):
        r = banc.envoie(chemin, **saisie, **champs)
        assert r.status_code == 422
        assert "Gardé &quot;tel quel&quot;" in r.text and 'value="Pas Valide"' in r.text
        assert re.search(r'<input id="adresse"[^>]*aria-describedby="adresse-aide adresse-erreur" '
                         r'aria-invalid="true"', r.text)
        assert 'id="adresse-erreur"' in r.text
        # Les gestes porteraient sur le texte enregistré, pas sur la saisie montrée.
        assert "Publier maintenant" not in r.text
    assert banc.article(a).version == 1


def test_une_adresse_deja_prise_se_dit_sur_le_champ(banc):
    banc.cree(adresse="prise")
    r = banc.envoie(**{**SAISIE, "adresse": "prise"})
    assert r.status_code == 422 and "Un autre article a déjà cette adresse." in r.text
    b = banc.cree(adresse="libre")
    r = banc.geste(b, "", **{**SAISIE, "adresse": "prise"})
    assert r.status_code == 422 and "Un autre article a déjà cette adresse." in r.text


def test_publier_un_brouillon_incomplet_nomme_les_champs_manquants(banc):
    a = banc.cree(resume="")
    r = banc.publie(a)
    assert r.status_code == 422 and "Le résumé est obligatoire." in r.text
    assert banc.etat(a) is Etat.BROUILLON


@pytest.mark.parametrize("quand, message", [
    ("2027-03-28T02:30", "n&#x27;existe pas à Paris"), ("2020-01-01T10:00", "dans le passé"),
    ("demain", "n&#x27;est pas valide"),
])
def test_une_date_refusee_est_expliquee_et_conservee(banc, quand, message):
    a = banc.cree()
    r = banc.geste(a, "programmer", quand=quand)
    assert r.status_code == 422 and message in r.text and f'value="{quand}"' in r.text
    assert banc.etat(a) is Etat.BROUILLON


def test_trente_mille_caracteres_accentues_passent_avec_leurs_fins_de_ligne(banc):
    lignes = "é" * 99 + "\n"
    texte = lignes * 300
    assert len(texte) == 30_000
    a = banc.cree(texte=texte.replace("\n", "\r\n"))
    assert banc.article(a).contenu.texte == texte


def test_un_caractere_nul_n_atteint_pas_la_base(banc):
    assert banc.article(banc.cree(texte="a\x00b")).contenu.texte == "ab"


def test_un_envoi_trop_gros_ou_illisible_est_refuse(banc):
    r = banc.envoie(**{**SAISIE, "texte": "x" * (256 * 1024)})
    assert r.status_code == 413 and "Rien n’a été enregistré." in r.text
    assert banc.client.post(REDACTION, content=b"\xff\xfe").status_code == 400
    assert not banc.depot_articles.articles


def test_un_article_absent_repond_404(banc):
    assert banc.client.get(f"{REDACTION}/inconnu").status_code == 404
    r = banc.envoie("/inconnu", **SAISIE, version=1)
    assert r.status_code == 404 and "Du texte." in r.text
    # Refusé pour sa date, puis relu : l'article a disparu entre-temps.
    assert banc.envoie("/inconnu/programmer", version=1, quand="demain").status_code == 404


def test_une_base_en_panne_repond_503_et_rend_le_texte(banc):
    a = banc.cree()
    banc.depot_articles.panne = True
    for chemin in ("", f"/redaction/{a}", f"/{a}/supprimer", f"/redaction/{a}/images/{a}"):
        assert banc.client.get(f"{RACINE}{chemin}").status_code == 503
    assert banc.envoie(f"/{a}/apercu", **SAISIE).status_code == 503
    r = banc.envoie(f"/{a}", **SAISIE, version=1)
    assert r.status_code == 503 and "Du texte." in r.text and "Rien n’a été enregistré." in r.text


def test_une_ecriture_faite_mais_non_journalisee_n_est_pas_annoncee_perdue(banc, caplog):
    banc.securite.panne = True
    a = banc.cree()
    assert a in banc.depot_articles.articles
    assert "non journalisé" in caplog.text


def test_la_page_de_redaction_porte_l_editeur_et_les_auteurs(banc):
    page = banc.client.get(f"{REDACTION}/nouveau").text
    assert 'data-caracteres="30000"' in page and 'data-images="10"' in page and 'data-octets="2097152"' in page
    assert re.findall(r'<option value="([^"]+)"', page) == ["Dr. Ahmed EL MOUATASSIM", "Waopron COULIBALY"]
    # Le seul script est celui du service, dans un fichier ; aucun style ni gestionnaire en ligne.
    assert re.findall(r"<script[^>]*>[^<]*", page) == re.findall(
        rf'<script type="module" src="{REDACTION}/statique/editeur\.js\?v=[0-9a-f]{{12}}">', page)
    assert len(re.findall("<script", page)) == 1
    assert "style=" not in page and not re.search(r"\son\w+=", page)


def test_un_texte_qui_commence_par_une_ligne_vide_la_garde(banc):
    a = banc.cree(texte="\nAprès")
    page = banc.client.get(f"{REDACTION}/{a}").text
    # Le navigateur avale le premier saut de ligne d'un textarea : il en faut deux.
    assert ">\n\nAprès</textarea>" in page


def test_l_apercu_echappe_tout_et_montre_la_video(banc):
    video = 'https://youtu.be/x?a=1&b="onclick="y'
    a = banc.cree(titre="<i>T</i>", adresse="t", resume="<i>R</i>", texte="<i>X</i>", video=video)
    page = banc.geste(a, "apercu", **{**SAISIE, "titre": "<i>T</i>", "resume": "<i>R</i>", "texte": "<i>X</i>",
                                      "video": video}).text
    # Le titre et le résumé sont du texte ; le texte, lui, perd la balise inconnue.
    assert "<i>" not in page and "<h1>&lt;i&gt;T&lt;/i&gt;</h1>" in page
    assert f'href="{html.escape(video, quote=True)}"' in page
    assert "Aperçu : (sans titre)" in banc.envoie("/apercu").text
    assert banc.article(a).version == 1 and len(banc.depot_articles.articles) == 1
