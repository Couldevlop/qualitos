"""Les pages publiques des articles : contenu, aperçu de partage, visibilité, en-têtes, panne."""

import html
import re
from datetime import datetime, timedelta, timezone

import pytest
from fastapi.testclient import TestClient

from app.api import construis
from app.articles.application import ServiceArticles
from app.articles.assainissement import assainis
from app.articles.domaine import Article, Contenu
from app.articles.web_public import ENTETES_SITE, _carte
from app.debit import Debit, DebitGlobal
from tests.faux import DepotArticlesMemoire, HorlogeUtc
from tests.test_articles_application import PDF, PNG, contenu

T0 = datetime(2027, 2, 22, 7, 30, tzinfo=timezone.utc)

# Recopiée de apps/site/nginx.conf : la page doit porter exactement la politique du site.
CSP_DU_SITE = (
    "default-src 'self'; script-src 'self'; style-src 'self' https://fonts.googleapis.com; "
    "font-src 'self' https://fonts.gstatic.com; img-src 'self' data:; connect-src 'self'; "
    "frame-ancestors 'none'; base-uri 'self'; form-action 'self'; object-src 'none'"
)


class Envoi:
    def envoie(self, demande):
        pass


class Vitrine:
    def __init__(self):
        self.horloge = HorlogeUtc(T0)
        self.depot = DepotArticlesMemoire()
        self.service = ServiceArticles(self.depot, self.horloge, assainis)
        self.app = construis(expediteur=Envoi(), debit=Debit(100, 3600), global_=DebitGlobal(100, 3600),
                             articles=self.service)
        self.client = TestClient(self.app, base_url="https://testserver", follow_redirects=False)

    def publie(self, quand=None, **modifs):
        a = self.service.cree(contenu(**modifs))
        return self.service.programme(a.identifiant, a.version, quand or self.horloge())


@pytest.fixture
def vitrine():
    return Vitrine()


def balise(page, nom):
    trouve = re.search(rf'<meta (?:property|name)="{re.escape(nom)}" content="([^"]*)">', page)
    return html.unescape(trouve.group(1)) if trouve else None


def test_la_page_montre_l_article_et_son_apercu_de_partage(vitrine):
    vitrine.publie(texte="<h2>Une partie</h2><p>Du <strong>gras</strong>.</p>")
    r = vitrine.client.get("/articles/cinq-etapes")
    assert r.status_code == 200 and r.headers["content-type"].startswith("text/html")
    page = r.text
    assert page.count("<h1") == 1 and "<h1>Cinq étapes pour un audit</h1>" in page
    assert ">22 février 2027</time> · Waopron COULIBALY" in page
    assert "<h2>Une partie</h2>" in page and "<strong>gras</strong>" in page
    assert '<link rel="canonical" href="https://qualitos.fr/articles/cinq-etapes">' in page
    attendues = {
        "og:title": "Cinq étapes pour un audit", "og:description": "Un résumé.", "og:type": "article",
        "og:url": "https://qualitos.fr/articles/cinq-etapes",
        "og:image": "https://qualitos.fr/assets/og-qualitos.jpg",
        "twitter:card": "summary_large_image", "twitter:title": "Cinq étapes pour un audit",
        "twitter:image": "https://qualitos.fr/assets/og-qualitos.jpg", "description": "Un résumé.",
    }
    assert {nom: balise(page, nom) for nom in attendues} == attendues
    assert 'href="/#contact"' in page and 'href="/devis.html"' in page and 'href="/articles"' in page
    assert "Télécharger le PDF" not in page and "Voir la vidéo" not in page


def test_les_fichiers_et_la_video_apparaissent_quand_ils_existent(vitrine):
    a = vitrine.publie(alt="Un relevé", video="https://www.youtube.com/watch?v=abc")
    vitrine.service.depose(a.identifiant, "image", PNG)
    a = vitrine.service.depose(a.identifiant, "pdf", PDF)
    page = vitrine.client.get("/articles/cinq-etapes").text
    assert balise(page, "og:image") == f"https://qualitos.fr/articles/fichiers/{a.image}"
    assert balise(page, "og:image:alt") == "Un relevé"
    assert f'src="/articles/fichiers/{a.image}" alt="Un relevé"' in page
    assert f'href="/articles/fichiers/{a.pdf}">Télécharger le PDF</a>' in page
    assert 'href="https://www.youtube.com/watch?v=abc"' in page
    assert f"/articles/fichiers/{a.image}" in vitrine.client.get("/articles").text


def test_l_adresse_de_la_video_est_echappee(vitrine):
    lien = 'https://www.youtube.com/watch?v=a&t=1"onmouseover="x'
    vitrine.publie(video=lien)
    page = vitrine.client.get("/articles/cinq-etapes").text
    assert f'href="{html.escape(lien, quote=True)}"' in page
    assert 'onmouseover="x' not in page


def test_un_titre_et_un_resume_hostiles_sont_echappes(vitrine):
    titre, resume = 'A "b" <c>', '"><script>x</script>'
    vitrine.publie(titre=titre, resume=resume)
    page = vitrine.client.get("/articles/cinq-etapes").text
    assert "<c>" not in page and "<script>x" not in page
    assert balise(page, "og:title") == titre and balise(page, "og:description") == resume
    assert "<h1>A &quot;b&quot; &lt;c&gt;</h1>" in page
    liste = vitrine.client.get("/articles").text
    assert "<c>" not in liste and "<script>x" not in liste


def test_un_article_non_public_repond_comme_un_inconnu(vitrine):
    inconnu = vitrine.client.get("/articles/inconnu")
    assert inconnu.status_code == 404
    vitrine.service.cree(contenu(adresse="brouillon"))
    vitrine.publie(quand=T0 + timedelta(minutes=1), adresse="programme")
    retire = vitrine.publie(adresse="retire")
    vitrine.service.retire(retire.identifiant, retire.version)
    for adresse in ("brouillon", "programme", "retire"):
        r = vitrine.client.get(f"/articles/{adresse}")
        assert (r.status_code, r.text, r.headers) == (404, inconnu.text, inconnu.headers)
    assert "Aucun article publié pour l’instant." in vitrine.client.get("/articles").text


def test_un_article_programme_sort_a_la_minute_dite(vitrine):
    vitrine.publie(quand=T0 + timedelta(minutes=5))
    vitrine.horloge.avance(minutes=4, seconds=59)
    assert vitrine.client.get("/articles/cinq-etapes").status_code == 404
    vitrine.horloge.avance(seconds=1)
    assert vitrine.client.get("/articles/cinq-etapes").status_code == 200


@pytest.mark.parametrize("chemin", ["/articles", "/articles/", "/articles/cinq-etapes", "/articles/sitemap.xml"])
def test_head_et_un_parametre_inconnu_repondent_200(vitrine, chemin):
    vitrine.publie()
    assert vitrine.client.head(chemin).status_code == 200
    assert vitrine.client.get(f"{chemin}?utm_source=linkedin").status_code == 200


@pytest.mark.parametrize("adresse", ["Majuscule", "a%00b", "a--b", "%F0%9F%98%80"])
def test_une_adresse_mal_formee_n_interroge_pas_la_base(vitrine, adresse):
    vitrine.depot.panne = True
    assert vitrine.client.get(f"/articles/{adresse}").status_code == 404


def test_la_liste_vide_le_dit(vitrine):
    r = vitrine.client.get("/articles")
    assert r.status_code == 200 and "Aucun article publié pour l’instant." in r.text
    assert "articles__pages" not in r.text


def test_la_liste_se_pagine_par_douze_du_plus_recent_au_plus_ancien(vitrine):
    for i in range(13):
        vitrine.publie(adresse=f"article-{i}", titre=f"Numéro {i}")
        vitrine.horloge.avance(minutes=1)
    une, deux = vitrine.client.get("/articles").text, vitrine.client.get("/articles?page=2").text
    assert une.count("articles__carte") == 12 and deux.count("articles__carte") == 1
    assert une.index("Numéro 12<") < une.index("Numéro 1<") and "Numéro 0<" in deux
    assert 'href="/articles?page=2" rel="next"' in une and 'rel="prev"' not in une
    assert 'href="/articles" rel="prev"' in deux and 'rel="next"' not in deux
    assert 'canonical" href="https://qualitos.fr/articles?page=2"' in deux


@pytest.mark.parametrize("page", ["0", "2", "-1", "abc", "", "²", "9" * 30])
def test_une_page_de_liste_hors_bornes_repond_404(vitrine, page):
    vitrine.publie()
    assert vitrine.client.get("/articles", params={"page": page}).status_code == 404


def test_le_plan_du_site_ne_liste_que_les_publies(vitrine):
    vitrine.publie()
    vitrine.publie(adresse="plus-tard", quand=T0 + timedelta(days=1))
    vitrine.service.cree(contenu(adresse="brouillon"))
    r = vitrine.client.get("/articles/sitemap.xml")
    assert r.headers["content-type"].startswith("application/xml")
    assert re.findall("<loc>(.*?)</loc>", r.text) == ["https://qualitos.fr/articles/cinq-etapes"]


@pytest.mark.parametrize("chemin", ["/articles", "/articles/cinq-etapes", "/articles/inconnu"])
def test_les_pages_portent_la_politique_du_site_et_aucun_script_en_ligne(vitrine, chemin):
    vitrine.publie()
    r = vitrine.client.get(chemin)
    assert r.headers["content-security-policy"] == CSP_DU_SITE
    for nom, valeur in ENTETES_SITE.items():
        assert r.headers[nom] == valeur
    assert r.headers["cache-control"] == "no-cache"
    assert re.findall(r"<script.*?</script>", r.text) == ['<script src="/audience.js"></script>']
    assert "style=" not in r.text


def test_une_base_en_panne_ne_ferme_que_la_rubrique(vitrine):
    vitrine.depot.panne = True
    for chemin in ("/articles", "/articles/cinq-etapes", "/articles/sitemap.xml"):
        r = vitrine.client.get(chemin)
        assert r.status_code == 503 and 'href="/"' in r.text
        assert r.headers["content-security-policy"] == CSP_DU_SITE
    assert vitrine.client.get("/healthz").status_code == 200
    assert vitrine.client.get("/api/contact/jeton").status_code == 200


def test_sans_base_configuree_la_rubrique_n_existe_pas(monkeypatch):
    for nom in ("SITE_PG_HOTE", "SITE_PG_BASE", "SITE_PG_UTILISATEUR", "SITE_PG_MOT_DE_PASSE"):
        monkeypatch.delenv(nom, raising=False)
    assert TestClient(construis(expediteur=Envoi())).get("/articles").status_code == 404


# --- la carte d'un article dans la liste ------------------------------------------------

def _article_de_liste(texte: str, image: str | None = None) -> Article:
    return Article("1", Contenu("Un <titre>", "un-titre", "Deux phrases. Pas plus.", "Waopron COULIBALY", texte,
                                "Image de tête", ""), datetime(2026, 12, 15, tzinfo=timezone.utc), False, 1, image, None)


IMAGE_DU_TEXTE = "0f0e0d0c-1111-4222-8333-444455556666"


def test_la_carte_montre_titre_description_et_bouton_lire():
    carte = _carte(_article_de_liste("<p>x</p>"))
    assert "Un &lt;titre&gt;" in carte and "Deux phrases. Pas plus." in carte and "<img" not in carte
    assert ('<a class="bouton bouton--signal" href="/articles/un-titre" '
            'aria-label="Lire : Un &lt;titre&gt;">Lire</a>') in carte


def test_la_carte_prend_l_image_de_tete_sinon_la_premiere_du_texte():
    texte = f'<figure><img src="/articles/fichiers/{IMAGE_DU_TEXTE}" alt="Une &quot;pièce&quot;"></figure>'
    sans, avec = _carte(_article_de_liste(texte)), _carte(_article_de_liste(texte, image="tete"))
    assert f'src="/articles/fichiers/{IMAGE_DU_TEXTE}" alt="Une &quot;pièce&quot;"' in sans
    assert 'src="/articles/fichiers/tete" alt="Image de tête"' in avec and IMAGE_DU_TEXTE not in avec
