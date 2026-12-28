"""Les pages publiques des articles : HTML rendu au serveur, comme les robots d'aperçu l'exigent.

L'en-tête et le pied sont ceux de `apps/site/devis.html` ; la feuille de style est
celle du site, demandée depuis la racine. Toute valeur affichée est échappée, sauf
le texte : il n'entre en base qu'assaini (`assainissement`).

Un article qui n'est pas public n'existe pas : brouillon, programmé, retiré ou
inconnu, la réponse est la même.
"""

from __future__ import annotations

import functools
import logging
from typing import Any, Callable

import anyio
from fastapi import APIRouter, Request, Response
from fastapi.responses import HTMLResponse, JSONResponse

from ..admin.web import e
from ..erreurs import DepotIndisponible
from .application import ServiceArticles
from .diffusion import Places, ReponseFichier
from .domaine import Article, Contenu, adresse_depuis, jour_paris
from .texte_riche import ADRESSE_IMAGES, lis as lis_le_texte

journal = logging.getLogger("site-contact.articles")

SITE = "https://qualitos.fr"
RACINE = "/articles"
ACCUEIL = ("/", "Retour à l’accueil")
IMAGE_PAR_DEFAUT = f"{SITE}/assets/og-qualitos.jpg"
ALT_PAR_DEFAUT = "Logo QualitOS, The Quality Operating System"

# Les en-têtes de apps/site/nginx.conf : ces pages sont servies au même domaine, elles
# portent la même politique (accord contrôlé par infra/onprem/tests/run-tests.sh).
ENTETES_SITE: dict[str, str] = {
    "X-Content-Type-Options": "nosniff",
    "X-Frame-Options": "DENY",
    "Referrer-Policy": "strict-origin-when-cross-origin",
    "Permissions-Policy": "camera=(), microphone=(), geolocation=()",
    "Content-Security-Policy": "default-src 'self'; script-src 'self'; style-src 'self' https://fonts.googleapis.com; font-src 'self' https://fonts.gstatic.com; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'; object-src 'none'",
}

# Les lectures en base des pages publiques ont leurs propres fils. Base muette, chacune
# attend plusieurs secondes : sur les fils communs, un afflux de visiteurs y bloquerait
# aussi la sonde de vitalité et le formulaire de démonstration.
LECTURES_SIMULTANEES = 8


def adresse_absolue(article: Article) -> str:
    return f"{SITE}{RACINE}/{article.contenu.adresse}"


def _balises(titre: str, description: str, adresse: str, genre: str, image: str, alt: str) -> str:
    """Les balises lues par les réseaux et les moteurs, toutes en adresses absolues."""
    proprietes = {"og:site_name": "QualitOS", "og:locale": "fr_FR", "og:type": genre, "og:url": adresse,
                  "og:title": titre, "og:description": description, "og:image": image, "og:image:alt": alt}
    noms = {"twitter:card": "summary_large_image", "twitter:title": titre,
            "twitter:description": description, "twitter:image": image}
    return (f'<link rel="canonical" href="{e(adresse)}">'
            f'<meta name="description" content="{e(description)}">'
            + "".join(f'<meta property="{cle}" content="{e(valeur)}">' for cle, valeur in proprietes.items())
            + "".join(f'<meta name="{cle}" content="{e(valeur)}">' for cle, valeur in noms.items()))


def _entoure(reponse: Response) -> Response:
    # no-cache : une correction se voit à la visite suivante, pas le lendemain.
    reponse.headers.update({**ENTETES_SITE, "Cache-Control": "no-cache"})
    return reponse


def _page(titre: str, contenu: str, balises: str = "", retour: tuple[str, str] = (RACINE, "Tous les articles"),
          code: int = 200) -> Response:
    corps = (
        '<!doctype html><html lang="fr"><head><meta charset="utf-8">'
        '<meta name="viewport" content="width=device-width, initial-scale=1">'
        f"<title>{e(titre)} | QualitOS</title>{balises}"
        '<link rel="icon" href="/assets/favicon-64.png" sizes="64x64">'
        '<link rel="apple-touch-icon" href="/assets/qualitos-marque.png">'
        '<link rel="preconnect" href="https://fonts.googleapis.com">'
        '<link rel="preconnect" href="https://fonts.gstatic.com" crossorigin>'
        '<link href="https://fonts.googleapis.com/css2?family=Archivo:wght@500;600;700&amp;'
        'family=IBM+Plex+Mono:wght@400;500&amp;family=IBM+Plex+Sans:wght@400;500;600&amp;display=swap" '
        'rel="stylesheet"><link rel="stylesheet" href="/styles.css"></head><body>'
        '<a class="saut-contenu" href="#contenu">Aller au contenu</a>'
        '<header class="entete"><div class="enveloppe entete__barre"><a class="marque" href="/">'
        '<span class="marque__haut"><img class="marque__sceau" src="/assets/qualitos-marque.png" alt="" '
        'width="256" height="256"><span class="marque__nom">Qualit<b>OS</b></span></span>'
        '<span class="marque__suite">The Quality Operating System</span></a>'
        f'<a class="entete__retour" href="{e(retour[0])}">{e(retour[1])}</a></div></header>'
        f'<main id="contenu"><section class="section"><div class="enveloppe">{contenu}</div></section></main>'
        '<footer class="pied"><div class="enveloppe"><div class="pied__barre">'
        '<img class="marque__sceau" src="/assets/qualitos-marque.png" alt="QualitOS" width="256" height="256">'
        '<p><a href="mailto:contact@qualitos.fr">contact@qualitos.fr</a> — '
        '<a class="num" href="tel:+330672447524">+33 (0)6 72 44 75 24</a></p></div></div></footer>'
        '<script src="/audience.js"></script></body></html>'
    )
    return _entoure(HTMLResponse(corps, status_code=code))


def _introuvable() -> Response:
    return _page("Page introuvable", '<div class="article"><h1>Page introuvable</h1>'
                 "<p>Cette adresse ne correspond à aucun article. "
                 f'<a href="{RACINE}">Voir tous les articles</a></p></div>', code=404)


def _indisponible() -> Response:
    return _page("Articles indisponibles", '<div class="article"><h1>Articles indisponibles</h1>'
                 "<p>Les articles ne peuvent pas être affichés pour le moment. Réessayez dans un instant.</p>"
                 '<p><a href="/">Retour à l’accueil</a></p></div>', retour=ACCUEIL, code=503)


def _occupe() -> Response:
    reponse = _page("Téléchargement en attente", '<div class="article"><h1>Trop de téléchargements en cours</h1>'
                    "<p>Réessayez dans quelques secondes.</p></div>", code=503)
    reponse.headers["Retry-After"] = "5"
    return reponse


def _date(article: Article) -> str:
    instant = article.publie_le
    assert instant is not None  # le dépôt ne rend ici que des articles sortis
    return f'<time datetime="{instant.isoformat()}">{e(jour_paris(instant))}</time>'


def corps_d_article(c: Contenu, texte: str, date: str, image: str | None, pdf: str | None) -> str:
    """L'article tel que le public le voit ; l'aperçu de l'administration rend le même.

    `texte` et `date` sont du HTML sûr, `image` et `pdf` des adresses.
    """
    figure = f'<img class="article__image" src="{e(image)}" alt="{e(c.alt)}">' if image else ""
    liens = ""
    if pdf:
        liens += f'<a class="bouton bouton--trait" href="{e(pdf)}">Télécharger le PDF</a>'
    if c.video:
        liens += f'<a class="bouton bouton--trait" href="{e(c.video)}" rel="noopener noreferrer">Voir la vidéo</a>'
    # Un tableau large défile dans son cadre, que le clavier peut atteindre. Le texte est
    # réécrit par l'assainisseur : `<table>` n'y a ni attribut ni autre graphie.
    texte = texte.replace("<table>", '<div class="tableau" role="region" aria-label="Tableau" tabindex="0"><table>')
    texte = texte.replace("</table>", "</table></div>")
    return (
        f'<article class="article"><p class="article__date">{date} · {e(c.auteur)}</p>'
        f'<h1>{e(c.titre)}</h1><p class="article__resume">{e(c.resume)}</p>{figure}'
        f'<div class="article__texte">{texte}</div>'
        + (f'<div class="article__liens">{liens}</div>' if liens else "")
        + '<div class="article__suite">'
        '<a class="bouton bouton--signal" href="/#contact">Demander une démonstration</a>'
        '<a class="bouton bouton--trait" href="/devis.html">Demander un devis</a></div></article>'
    )


def _article(article: Article) -> Response:
    c = article.contenu
    fichier = f"{RACINE}/fichiers/{article.image}" if article.image else None
    contenu = corps_d_article(c, c.texte, _date(article), fichier,
                              f"{RACINE}/fichiers/{article.pdf}" if article.pdf else None)
    image, alt = (f"{SITE}{fichier}", c.alt) if fichier else (IMAGE_PAR_DEFAUT, ALT_PAR_DEFAUT)
    return _page(c.titre, contenu, _balises(c.titre, c.resume, adresse_absolue(article), "article", image, alt))


def _illustration(article: Article) -> tuple[str, str] | None:
    """L'image de la carte et son texte : l'image de tête, sinon la première image du texte."""
    if article.image:
        return f"{RACINE}/fichiers/{article.image}", article.contenu.alt
    images = lis_le_texte(article.contenu.texte).images
    return (f"{ADRESSE_IMAGES}{images[0].identifiant}", images[0].alt) if images else None


def _carte(article: Article) -> str:
    c = article.contenu
    illustration = _illustration(article)
    image = (f'<img class="articles__image" src="{e(illustration[0])}" alt="{e(illustration[1])}" '
             'loading="lazy">') if illustration else ""
    return (f'<li class="articles__carte">{image}<p class="article__date">{_date(article)}</p>'
            f'<h2><a href="{RACINE}/{e(c.adresse)}">{e(c.titre)}</a></h2><p>{e(c.resume)}</p>'
            f'<a class="bouton bouton--signal" href="{RACINE}/{e(c.adresse)}" aria-label="Lire : {e(c.titre)}">Lire</a></li>')


def _adresse_de_page(page: int) -> str:
    return RACINE if page == 1 else f"{RACINE}?page={page}"


def _liste(articles: list[Article], page: int, pages: int) -> Response:
    if articles:
        corps = f'<ul class="articles__liste">{"".join(_carte(a) for a in articles)}</ul>'
    else:
        corps = "<p>Aucun article publié pour l’instant.</p>"
    if pages > 1:
        recents = f'<a href="{_adresse_de_page(page - 1)}" rel="prev">Articles plus récents</a>' if page > 1 else ""
        anciens = f'<a href="{_adresse_de_page(page + 1)}" rel="next">Articles plus anciens</a>' if page < pages else ""
        corps += (f'<nav class="articles__pages" aria-label="Pages d’articles">{recents}'
                  f"<span>Page {page} sur {pages}</span>{anciens}</nav>")
    titre = "Articles" if page == 1 else f"Articles, page {page}"
    balises = _balises(titre, "Les articles de QualitOS.", f"{SITE}{_adresse_de_page(page)}", "website",
                       IMAGE_PAR_DEFAUT, ALT_PAR_DEFAUT)
    return _page(titre, f'<div class="articles"><h1>Articles</h1>{corps}</div>', balises, retour=ACCUEIL)


def _numero(saisie: str) -> int | None:
    return int(saisie) if saisie.isascii() and saisie.isdigit() and len(saisie) <= 6 else None


def routes_publiques(service: ServiceArticles, places: Places | None = None) -> APIRouter:
    routes = APIRouter()
    envois = places if places is not None else Places()
    lectures = anyio.CapacityLimiter(LECTURES_SIMULTANEES)

    async def lis(fonction: Callable[..., Any], *arguments: Any) -> Any:
        return await anyio.to_thread.run_sync(functools.partial(fonction, *arguments), limiter=lectures)

    def page_publique(chemin: str) -> Callable:
        """Déclare une page en GET et HEAD (robots d'aperçu) ; base en panne, elle répond 503."""
        def decore(gestionnaire: Callable) -> Callable:
            @functools.wraps(gestionnaire)
            async def garde(*args: Any, **kwargs: Any) -> Response:
                try:
                    return await gestionnaire(*args, **kwargs)
                except DepotIndisponible as echec:
                    journal.error("articles indisponibles : %s", echec)
                    return _indisponible()
            routes.add_api_route(chemin, garde, methods=["GET", "HEAD"])
            return gestionnaire
        return decore

    @page_publique(RACINE)
    @page_publique(f"{RACINE}/")
    async def liste(requete: Request) -> Response:
        page = _numero(requete.query_params.get("page", "1"))
        if page is None:
            return _introuvable()
        articles, pages = await lis(service.publics, page)
        if not 1 <= page <= pages:
            return _introuvable()
        return _liste(articles, page, pages)

    @page_publique(f"{RACINE}/sitemap.xml")
    async def plan_du_site() -> Response:
        adresses = "".join(f"<url><loc>{e(adresse_absolue(a))}</loc></url>" for a in await lis(service.tous_publics))
        return _entoure(Response('<?xml version="1.0" encoding="UTF-8"?>'
                                 '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">'
                                 f"{adresses}</urlset>", media_type="application/xml"))

    # Un point dans le nom : aucune adresse d'article ne peut lui ressembler.
    @routes.api_route(f"{RACINE}/dernier.json", methods=["GET", "HEAD"])
    async def dernier() -> Response:
        """Le titre et l'adresse du dernier article sorti, pour la ligne « Flash info » de l'accueil."""
        try:
            article = await lis(service.dernier)
        except DepotIndisponible as echec:
            journal.error("dernier article indisponible : %s", echec)
            return _entoure(JSONResponse({"article": None}, status_code=503))
        reponse = _entoure(JSONResponse({"article": {
            "titre": article.contenu.titre, "adresse": f"{RACINE}/{article.contenu.adresse}"} if article else None}))
        reponse.headers["Cache-Control"] = "public, max-age=60"
        return reponse

    @page_publique(f"{RACINE}/fichiers/{{identifiant}}")
    async def fichier(identifiant: str) -> Response:
        trouve = await lis(service.fichier_public, identifiant)
        if trouve is None:
            return _introuvable()
        # Un fichier remplacé change d'adresse : la copie gardée une heure n'est jamais fausse.
        return ReponseFichier(trouve, envois, {**ENTETES_SITE, "Cache-Control": "public, max-age=3600"}, _occupe())

    @page_publique(f"{RACINE}/{{adresse}}")
    async def article(adresse: str) -> Response:
        # Une adresse mal formée n'a aucun article : la base n'est pas interrogée.
        if adresse != adresse_depuis(adresse):
            return _introuvable()
        trouve = await lis(service.public, adresse)
        return _article(trouve) if trouve else _introuvable()

    return routes
