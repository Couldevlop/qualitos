"""L'image et le PDF des articles : dépôt, refus, diffusion bornée, visiteur qui coupe."""

import asyncio
import re

import httpx
import pytest
from fastapi import FastAPI

from app.articles.diffusion import Places
from app.articles.domaine import Etat
from app.articles.fichiers import MIO, MORCEAU
from app.articles.web_public import routes_publiques
from tests.test_articles_admin import RACINE, SAISIE, Redaction
from tests.test_articles_application import PDF, PNG
from tests.test_articles_public import CSP_DU_SITE, Vitrine

JPEG = b"\xff\xd8\xff" + b"z" * 100


@pytest.fixture
def banc():
    return Redaction()


def joint(banc, article, genre, octets, jeton=None, nom="x.bin"):
    return banc.client.post(f"{RACINE}/{article}/fichiers/{genre}", data={"csrf": jeton or banc.jeton},
                            files={"fichier": (nom, octets, "text/html")})


def test_depot_remplacement_et_retrait_d_une_image(banc):
    a = banc.cree(adresse="un", alt="Un relevé")
    banc.geste(a, "publier", quand="maintenant")
    assert joint(banc, a, "image", PNG).status_code == 303
    premiere = re.search(r'src="(/articles/fichiers/[^"]+)"', banc.client.get("/articles/un").text).group(1)
    r = banc.client.get(premiere)
    # Le type vient des premiers octets, pas de celui qu'annonçait l'envoi.
    assert (r.status_code, r.content, r.headers["content-type"]) == (200, PNG, "image/png")
    assert r.headers["cache-control"] == "public, max-age=3600"
    assert r.headers["x-content-type-options"] == "nosniff"
    assert r.headers["content-security-policy"] == CSP_DU_SITE and "content-disposition" not in r.headers

    assert joint(banc, a, "image", JPEG).status_code == 303
    seconde = re.search(r'src="(/articles/fichiers/[^"]+)"', banc.client.get("/articles/un").text).group(1)
    assert seconde != premiere and banc.client.get(premiere).status_code == 404
    assert banc.client.get(seconde).headers["content-type"] == "image/jpeg"

    assert banc.envoie(f"/{a}/fichiers/image/enlever").status_code == 303
    assert banc.client.get(seconde).status_code == 404
    assert [x[0] for x in banc.evenements()[-1:]] == ["publication d'article"]
    assert [x.evenement for x in banc.securite.entrees[-3:]] == ["dépôt d'image", "dépôt d'image", "retrait d'image"]
    assert {(x.objet, x.compte) for x in banc.securite.entrees[-3:]} == {(a, "redaction")}


def test_le_pdf_se_telecharge_sous_l_adresse_de_l_article(banc):
    a = banc.cree(adresse="un")
    assert joint(banc, a, "pdf", PDF, nom='"><x.exe').status_code == 303
    banc.geste(a, "publier", quand="maintenant")
    chemin = re.search(r'href="(/articles/fichiers/[^"]+)"', banc.client.get("/articles/un").text).group(1)
    r = banc.client.get(chemin)
    assert r.content == PDF and r.headers["content-type"] == "application/pdf"
    assert r.headers["content-disposition"] == 'attachment; filename="un.pdf"'
    tete = banc.client.head(chemin)
    assert (tete.status_code, tete.content, tete.headers["content-length"]) == (200, b"", str(len(PDF)))


def test_un_fichier_d_article_non_public_reste_dans_l_administration(banc):
    a = banc.cree(adresse="un", alt="Un relevé")
    joint(banc, a, "image", PNG)
    joint(banc, a, "pdf", PDF)
    identifiants = [f[0] for f in banc.depot_articles.fichiers.values()]
    for i in [*identifiants, "pas-un-identifiant"]:
        assert banc.client.get(f"/articles/fichiers/{i}").status_code == 404
    page = banc.client.get(f"{RACINE}/{a}").text
    assert f'src="{RACINE}/{a}/fichiers/image" alt="Un relevé"' in page and "Enlever" in page
    assert f'href="{RACINE}/{a}/fichiers/pdf"' in banc.client.get(f"{RACINE}/{a}/apercu").text
    r = banc.client.get(f"{RACINE}/{a}/fichiers/image")
    assert r.content == PNG and r.headers["cache-control"] == "no-store"
    assert "default-src 'none'" in r.headers["content-security-policy"]
    assert banc.client.get(f"{RACINE}/{a}/fichiers/autre").status_code == 404
    banc.depot_articles.panne = True
    assert banc.client.get(f"{RACINE}/{a}/fichiers/image").status_code == 503
    banc.client.cookies.clear()
    assert banc.client.get(f"{RACINE}/{a}/fichiers/image").status_code == 303


@pytest.mark.parametrize("genre, octets, message", [
    ("image", b"<svg onload=x>", "PNG ou JPEG"), ("image", PDF, "PNG ou JPEG"), ("pdf", PNG, "au format PDF"),
    ("image", b"", "est vide"), ("image", PNG + b"x" * (2 * MIO), "dépasse 2 Mio"),
])
def test_un_faux_type_ou_un_fichier_trop_gros_est_refuse_sur_son_champ(banc, genre, octets, message):
    a = banc.cree()
    r = joint(banc, a, genre, octets)
    assert r.status_code == 422 and message in r.text and f'id="{genre}-erreur"' in r.text
    assert not banc.depot_articles.fichiers


def test_une_image_sans_texte_de_remplacement_est_refusee_sur_un_article_publie(banc):
    a = banc.cree()
    banc.geste(a, "publier", quand="maintenant")
    r = joint(banc, a, "image", PNG)
    assert r.status_code == 422 and 'id="alt-erreur"' in r.text
    assert banc.etat(a) is Etat.PUBLIE and not banc.depot_articles.fichiers


def test_le_total_atteint_se_dit_clairement(banc):
    a = banc.cree()
    banc.depot_articles.total_max = 50
    r = joint(banc, a, "pdf", PDF)
    assert r.status_code == 422 and "200 Mio prévus" in r.text


def test_un_depot_sans_bon_jeton_sur_un_genre_ou_un_article_inconnu(banc):
    a = banc.cree()
    assert joint(banc, a, "pdf", PDF, jeton="faux").status_code == 403
    assert joint(banc, a, "autre", PDF).status_code == 404
    assert banc.envoie(f"/{a}/fichiers/autre/enlever").status_code == 404
    assert banc.client.post(f"{RACINE}/{a}/fichiers/pdf/enlever", data={"csrf": "faux"}).status_code == 403
    assert joint(banc, "inconnu", "pdf", PDF).status_code == 404
    banc.depot_articles.panne = True
    assert joint(banc, a, "pdf", PDF).status_code == 503
    assert banc.envoie(f"/{a}/fichiers/pdf/enlever").status_code == 503
    assert not banc.depot_articles.fichiers


def test_la_taille_annoncee_est_exigee_et_bornee(banc):
    chemin = f"{RACINE}/{banc.cree()}/fichiers/pdf"
    multipart = {"content-type": "multipart/form-data; boundary=b"}
    # Un corps en flux n'annonce pas sa taille.
    assert banc.client.post(chemin, content=iter([b"x"]), headers=multipart).status_code == 411
    for taille in (13 * MIO + 1, "9" * 400):
        r = banc.client.post(chemin, content=b"x", headers={**multipart, "content-length": str(taille)})
        assert r.status_code == 413 and "13 Mio" in r.text


def test_un_envoi_qui_n_est_pas_un_formulaire_de_fichier_est_illisible(banc):
    chemin = f"{RACINE}/{banc.cree()}/fichiers/pdf"
    assert banc.client.post(chemin, data={"csrf": banc.jeton}).status_code == 400
    assert banc.client.post(chemin, content=b"n'importe quoi",
                            headers={"content-type": "multipart/form-data; boundary=b"}).status_code == 400
    # Le champ existe, mais ce n'est pas un fichier.
    r = banc.client.post(chemin, data={"csrf": banc.jeton}, files={"autre": ("x", PDF)})
    assert r.status_code == 400
    # Un deuxième fichier dépasse ce que le formulaire admet.
    r = banc.client.post(chemin, data={"csrf": banc.jeton}, files=[("fichier", ("a", PDF)), ("fichier", ("b", PDF))])
    assert r.status_code == 400


# --- au niveau du protocole ---------------------------------------------------------

def portee(chemin, methode="GET", entetes=(), version="2.4"):
    return {"type": "http", "asgi": {"version": "3.0", "spec_version": version}, "http_version": "1.1",
            "method": methode, "scheme": "https", "path": chemin, "raw_path": chemin.encode(), "query_string": b"",
            "root_path": "", "headers": list(entetes), "client": ("1.2.3.4", 1), "server": ("testserver", 443)}


def test_sans_session_le_corps_n_est_pas_lu(banc):
    a = banc.cree()
    recu = []

    async def receive():
        raise AssertionError("le corps a été lu")

    async def send(message):
        recu.append(message)

    entetes = [(b"content-type", b"multipart/form-data; boundary=b"), (b"content-length", b"10000000")]
    asyncio.run(banc.app(portee(f"{RACINE}/{a}/fichiers/pdf", "POST", entetes), receive, send))
    assert recu[0]["status"] == 401
    assert "choisir de nouveau" in recu[1]["body"].decode()


def client_de(app):
    return httpx.AsyncClient(transport=httpx.ASGITransport(app=app), base_url="https://testserver")


def test_douze_images_demandees_ensemble_sont_toutes_servies():
    vitrine = Vitrine()
    images = []
    for i in range(12):
        a = vitrine.publie(adresse=f"article-{i}", alt="Un relevé")
        images.append(vitrine.service.depose(a.identifiant, "image", PNG + bytes([i])).image)

    async def essai():
        async with client_de(vitrine.app) as client:
            return await asyncio.gather(*(client.get(f"/articles/fichiers/{i}") for i in images))

    reponses = asyncio.run(essai())
    assert [r.status_code for r in reponses] == [200] * 12
    assert [r.content for r in reponses] == [PNG + bytes([i]) for i in range(12)]


def test_seize_envois_bloques_ne_genent_ni_la_sonde_ni_le_formulaire():
    vitrine = Vitrine()
    pdf = vitrine.service.depose(vitrine.publie().identifiant, "pdf", PDF).pdf

    async def essai():
        reprise, bloques = asyncio.Event(), asyncio.Semaphore(0)

        async def receive():
            await asyncio.Event().wait()

        async def send(message):
            if message["type"] == "http.response.body":
                bloques.release()
                await reprise.wait()

        envois = [asyncio.create_task(vitrine.app(portee(f"/articles/fichiers/{pdf}"), receive, send))
                  for _ in range(16)]
        for _ in range(16):
            await asyncio.wait_for(bloques.acquire(), 5)
        async with client_de(vitrine.app) as client:
            for chemin in ("/healthz", "/api/contact/jeton", "/articles"):
                assert (await asyncio.wait_for(client.get(chemin), 2)).status_code == 200
            # Le dix-septième attend, puis passe dès qu'une place se libère.
            suivant = asyncio.create_task(client.get(f"/articles/fichiers/{pdf}"))
            await asyncio.sleep(0.05)
            assert not suivant.done()
            reprise.set()
            assert (await asyncio.wait_for(suivant, 5)).content == PDF
        await asyncio.gather(*envois)

    asyncio.run(essai())


def _une_place(attente_s=0.05):
    vitrine = Vitrine()
    pdf = vitrine.service.depose(vitrine.publie().identifiant, "pdf", PDF + b"x" * MORCEAU).pdf
    app = FastAPI()
    app.include_router(routes_publiques(vitrine.service, Places(1, attente_s)))
    return app, f"/articles/fichiers/{pdf}"


def test_sans_place_libre_a_temps_la_reponse_invite_a_reessayer():
    app, chemin = _une_place()

    async def essai():
        reprise, commence = asyncio.Event(), asyncio.Event()

        async def receive():
            await asyncio.Event().wait()

        async def send(message):
            commence.set()
            await reprise.wait()

        premier = asyncio.create_task(app(portee(chemin), receive, send))
        await asyncio.wait_for(commence.wait(), 5)
        async with client_de(app) as client:
            r = await client.get(chemin)
            assert r.status_code == 503 and r.headers["retry-after"] == "5"
            assert (await client.head(chemin)).status_code == 200  # un HEAD ne prend pas de place
        reprise.set()
        await premier

    asyncio.run(essai())


@pytest.mark.parametrize("version", ["2.0", "2.4"])
def test_une_place_est_rendue_quand_le_visiteur_coupe(version):
    app, chemin = _une_place()

    async def essai():
        async def receive():
            return {"type": "http.disconnect"}

        async def send(message):
            raise OSError("connexion fermée")

        for _ in range(3):
            with pytest.raises(BaseException):
                await app(portee(chemin, version=version), receive, send)
        async with client_de(app) as client:
            assert (await client.get(chemin)).status_code == 200

    asyncio.run(essai())


def test_l_administration_borne_aussi_ses_envois(banc):
    a = banc.cree()
    joint(banc, a, "pdf", PDF)
    r = banc.client.get(f"{RACINE}/{a}/fichiers/pdf")
    assert r.status_code == 200 and r.headers["content-disposition"].endswith(f'"{banc.article(a).contenu.adresse}.pdf"')
    assert SAISIE["texte"] not in r.text
