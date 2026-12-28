"""L'éditeur visuel vu du serveur : politiques de contenu, images du texte, fichiers servis, dépêche."""

import re
import uuid

import pytest

from app.articles.domaine import IMAGES_DEPOSEES_MAX, IMAGES_MAX, Etat
from app.articles.fichiers import MIO
from app.articles.web_editeur import CSP_APERCU, CSP_REDACTION, Editeur
from tests.test_articles_admin import RACINE, REDACTION, SAISIE, Redaction
from tests.test_articles_application import PDF, PNG

SAISIE = {**SAISIE, "adresse": "un"}


@pytest.fixture
def banc():
    return Redaction()


def envoie_image(banc, article, octets=PNG, jeton=None):
    return banc.client.post(f"{REDACTION}/{article}/images", data={"csrf": jeton or banc.jeton},
                            files={"fichier": ("x.bin", octets, "application/octet-stream")})


def image(banc, article):
    r = envoie_image(banc, article)
    assert r.status_code == 201, r.text
    return r.json()["adresse"]


def cite(adresse, alt="Un schéma"):
    return f'<p>Avant</p><figure class="taille-petite position-gauche"><img src="{adresse}" alt="{alt}"></figure>'


# --- politiques de contenu -----------------------------------------------------------

def test_le_script_n_est_permis_que_sur_les_pages_de_redaction(banc):
    a = banc.cree()
    for chemin in (f"{REDACTION}/nouveau", f"{REDACTION}/{a}"):
        assert banc.client.get(chemin).headers["content-security-policy"] == CSP_REDACTION
    refuse = banc.geste(a, "", **{**SAISIE, "adresse": "Non Valide"})
    assert refuse.status_code == 422 and refuse.headers["content-security-policy"] == CSP_REDACTION
    assert "unsafe" not in CSP_REDACTION and "http" not in CSP_REDACTION
    for r in (banc.client.get(RACINE), banc.client.get(f"{RACINE}/{a}/supprimer"),
              banc.geste(a, "apercu", **SAISIE), banc.envoie(f"/{a}", version=99, **SAISIE)):
        assert "script-src" not in r.headers["content-security-policy"] and "<script" not in r.text
        assert r.headers["cache-control"] == "no-store"
    assert "script" not in CSP_APERCU and "connect" not in CSP_APERCU


def test_les_fichiers_de_l_editeur_sont_servis_et_aucun_autre(tmp_path):
    (tmp_path / "editeur.js").write_text("1", encoding="utf-8")
    (tmp_path / "LICENCES.txt").write_text("MIT", encoding="utf-8")
    editeur = Editeur("/r", tmp_path)
    r = editeur.sert("editeur.js")
    assert r.headers["content-type"] == "text/javascript; charset=utf-8" and "immutable" in r.headers["cache-control"]
    assert r.headers["x-content-type-options"] == "nosniff"
    assert editeur.sert("LICENCES.txt") is None and editeur.sert("../web_editeur.py") is None
    avant = editeur.tete()
    (tmp_path / "editeur.js").write_text("2", encoding="utf-8")
    assert Editeur("/r", tmp_path).tete() != avant


def test_sans_les_fichiers_de_l_editeur_la_page_s_ouvre_et_un_fichier_inconnu_mene_a_la_connexion(banc, tmp_path, caplog):
    Editeur("/r", tmp_path)
    assert "éditeur visuel absent" in caplog.text
    assert banc.client.get(f"{REDACTION}/statique/inconnu.js").status_code == 303


# --- images du texte -----------------------------------------------------------------

def test_une_image_du_texte_du_depot_a_la_page_publique(banc):
    a = banc.cree(adresse="un")
    adresse = image(banc, a)
    identifiant = adresse.rsplit("/", 1)[1]
    publique = f"/articles/fichiers/{identifiant}"
    assert banc.article(a).version == 1  # le dépôt ne périme pas la page ouverte
    r = banc.client.get(adresse)
    assert r.content == PNG and r.headers["content-type"] == "image/png"
    assert r.headers["cache-control"] == "private, max-age=3600"

    assert banc.geste(a, "", **{**SAISIE, "texte": cite(adresse)}).status_code == 303
    assert f'src="{publique}"' in banc.article(a).contenu.texte
    # L'éditeur et l'aperçu la prennent dans l'administration : au public, un brouillon ne montre rien.
    assert f"src=&quot;{adresse}&quot;" in banc.client.get(f"{REDACTION}/{a}").text
    assert f'src="{adresse}"' in banc.geste(a, "apercu", **{**SAISIE, "texte": cite(adresse)}).text
    assert banc.client.get(publique).status_code == 404

    assert banc.publie(a).status_code == 303
    assert f'<img src="{publique}" alt="Un schéma">' in banc.client.get("/articles/un").text
    assert banc.client.get(publique).content == PNG
    assert banc.geste(a, "retirer").status_code == 303
    assert banc.client.get(publique).status_code == 404


def test_une_image_deposee_mais_absente_du_texte_reste_invisible(banc):
    a = banc.cree(adresse="un")
    identifiant = image(banc, a).rsplit("/", 1)[1]
    banc.publie(a)
    assert banc.etat(a) is Etat.PUBLIE and banc.client.get(f"/articles/fichiers/{identifiant}").status_code == 404


def test_l_image_d_un_autre_article_est_refusee(banc):
    a, b = banc.cree(adresse="un"), banc.cree(adresse="deux")
    adresse = image(banc, a)
    identifiant = adresse.rsplit("/", 1)[1]
    for src in (adresse, f"/articles/fichiers/{identifiant}", f"/articles/fichiers/{uuid.uuid4()}"):
        r = banc.geste(b, "", **{**SAISIE, "adresse": "deux", "texte": cite(src)})
        assert r.status_code == 422 and banc.article(b).version == 1
    assert banc.client.get(f"{REDACTION}/{b}/images/{identifiant}").status_code == 404


def test_une_image_sans_description_attend_pour_publier_pas_pour_enregistrer(banc):
    a = banc.cree(adresse="un")
    texte = cite(image(banc, a), alt="")
    assert banc.geste(a, "", **{**SAISIE, "texte": texte}).status_code == 303
    r = banc.geste(a, "", suite="publier", **{**SAISIE, "texte": texte})
    assert r.status_code == 422 and "remplacement" in r.text and banc.etat(a) is Etat.BROUILLON


def test_les_images_refusees_le_disent_en_json(banc):
    a = banc.cree()
    for octets, code in ((PDF, 422), (b"<svg onload=alert(1)>", 422), (b"", 422), (PNG + b"x" * (2 * MIO), 422)):
        r = envoie_image(banc, a, octets)
        assert r.status_code == code and r.json()["message"], octets[:10]
    assert envoie_image(banc, a, jeton="faux").status_code == 403
    assert envoie_image(banc, str(uuid.uuid4())).status_code == 404
    banc.depot_articles.total_max = 10
    assert "200 Mio" in envoie_image(banc, a).json()["message"]
    banc.depot_articles.panne = True
    assert envoie_image(banc, a).status_code == 503
    assert not banc.depot_articles.images


def test_dix_images_dans_le_texte_vingt_deposees(banc):
    a = banc.cree(adresse="un")
    adresses = [image(banc, a) for _ in range(IMAGES_DEPOSEES_MAX)]
    assert envoie_image(banc, a).status_code == 422
    dix = "".join(cite(x) for x in adresses[:IMAGES_MAX])
    assert banc.geste(a, "", **{**SAISIE, "texte": dix}).status_code == 303
    r = banc.geste(a, "", **{**SAISIE, "texte": dix + cite(adresses[10])})
    assert r.status_code == 422 and "plus de 10 images" in r.text


# --- enregistrement --------------------------------------------------------------------

def test_l_editeur_cree_le_brouillon_lui_meme_et_recoit_du_json(banc):
    r = banc.client.post(REDACTION, data={"csrf": banc.jeton, **SAISIE}, headers={"Accept": "application/json"})
    assert r.status_code == 201
    assert banc.article(r.json()["article"]).version == r.json()["version"]


def test_creer_et_publier_d_un_seul_geste(banc):
    assert banc.envoie(**SAISIE, suite="publier").status_code == 303
    assert banc.client.get("/articles/un").status_code == 200
    r = banc.envoie(**{**SAISIE, "adresse": "deux", "resume": ""}, suite="publier")
    assert r.status_code == 422 and len(banc.depot_articles.articles) == 1


def test_un_html_trop_lourd_est_refuse(banc):
    a = banc.cree()
    lourd = "<p><strong>a</strong></p>" * 9_000
    r = banc.geste(a, "", **{**SAISIE, "texte": lourd})
    assert r.status_code == 422 and "trop lourde" in r.text and banc.article(a).version == 1


@pytest.mark.parametrize("origine, rendu", [("cross-site", False), ("same-site", False), ("same-origin", True)])
def test_une_saisie_postee_d_un_autre_site_n_est_pas_affichee(banc, origine, rendu):
    r = banc.client.post(REDACTION, data={"csrf": "faux", **SAISIE}, headers={"Sec-Fetch-Site": origine})
    assert r.status_code == 403 and ("Du texte." in r.text) is rendu


# --- la dépêche ------------------------------------------------------------------------

def test_la_depeche_ne_connait_que_le_dernier_article_publie(banc):
    def depeche():
        r = banc.client.get("/articles/dernier.json")
        assert r.status_code == 200 and r.headers["cache-control"] == "public, max-age=60"
        assert r.headers["content-type"].startswith("application/json")
        return r.json()["article"]

    assert depeche() is None
    a = banc.cree(titre="<b>Un</b>", adresse="un")
    assert depeche() is None
    banc.publie(a)
    assert depeche() == {"titre": "<b>Un</b>", "adresse": "/articles/un"}
    b = banc.cree(titre="Deux", adresse="deux")
    assert banc.geste(b, "programmer", quand="2026-12-15T11:05").status_code == 303
    assert depeche()["adresse"] == "/articles/un"
    banc.horloge.avance(minutes=6)
    assert depeche()["adresse"] == "/articles/deux"
    banc.geste(b, "retirer")
    assert depeche()["adresse"] == "/articles/un"
    banc.depot_articles.panne = True
    r = banc.client.get("/articles/dernier.json")
    assert r.status_code == 503 and r.json() == {"article": None}


def test_aucun_article_ne_peut_prendre_l_adresse_de_la_depeche(banc):
    r = banc.envoie(**{**SAISIE, "adresse": "dernier.json"})
    assert r.status_code == 422 and re.search("minuscules", r.text)


def test_un_tableau_public_defile_au_clavier(banc):
    a = banc.cree(adresse="un", texte="<table><tbody><tr><td>x</td></tr></tbody></table>")
    banc.publie(a)
    page = banc.client.get("/articles/un").text
    assert '<div class="tableau" role="region" aria-label="Tableau" tabindex="0"><table>' in page
