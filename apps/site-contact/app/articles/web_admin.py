"""La rédaction des articles dans l'administration : HTML rendu au serveur, aucun script.

Un texte long ne doit jamais se perdre : quand un envoi est refusé (session
expirée, version dépassée, base en panne), la page de refus réaffiche la saisie,
échappée, pour qu'on puisse la copier, et dit que rien n'est enregistré.

Le journal retient l'événement, le compte et l'identifiant de l'article, jamais
son titre ni son texte.
"""

from __future__ import annotations

import logging
from typing import Callable

from fastapi import APIRouter, Request, Response, status
from fastapi.responses import RedirectResponse
from starlette.concurrency import run_in_threadpool
from starlette.datastructures import UploadFile
from starlette.exceptions import HTTPException

from ..admin.application import ServiceConnexion, Sessions
from ..admin.domaine import Session
from ..admin.web import (
    ENTETES, PREFIXE, FormulaireTropGros, e, entoure, indisponible, lis_formulaire, page, refus_non_connecte,
    session_de,
)
from ..erreurs import DepotIndisponible
from .application import GENRES, ServiceArticles
from .diffusion import Places, ReponseFichier
from .domaine import (
    AUTEURS, LIMITES, AdresseDejaPrise, Article, ArticleIntrouvable, ArticleInvalide, ConflitDeVersion, Contenu,
    Etat, PlaceEpuisee, adresse_depuis, affiche_paris, instant_paris, saisie_paris,
)
from .fichiers import MIO, TAILLE_MAX, TOTAL_MAX, FichierRefuse
from .texte import rendu

journal = logging.getLogger("site-contact.articles")

RACINE = f"{PREFIXE}/articles"
TAILLE_TEXTE_MAX = 256 * 1024
CHAMPS_MAX = 12
# Le PDF le plus gros (10 Mio) et l'enveloppe du formulaire ; l'ingress porte la même borne.
TAILLE_ENVOI_MAX = 13 * MIO

# Par genre : l'intitulé, le type proposé au choix de fichier, la consigne, les événements du journal.
FICHIERS = {
    "image": ("Image", "image/png,image/jpeg", f"PNG ou JPEG, {TAILLE_MAX['image'] // MIO} Mio au plus, "
              "1200 × 630 conseillé. Une image demande son texte de remplacement.",
              "dépôt d'image", "retrait d'image"),
    "pdf": ("Document PDF", "application/pdf", f"PDF, {TAILLE_MAX['pdf'] // MIO} Mio au plus.",
            "dépôt de PDF", "retrait de PDF"),
}

ETATS = {Etat.BROUILLON: "Brouillon", Etat.PROGRAMME: "Programmé", Etat.PUBLIE: "Publié", Etat.RETIRE: "Retiré"}

INTITULES = {
    "titre": "Titre", "adresse": "Adresse", "resume": "Résumé", "auteur": "Auteur", "texte": "Texte",
    "alt": "Texte de remplacement de l’image", "video": "Lien de la vidéo",
}

SYNTAXE = (
    '<aside class="syntaxe" id="texte-aide"><h3>Mise en forme</h3><ul>'
    "<li>Une ligne vide sépare deux paragraphes.</li>"
    "<li><code>## Intertitre</code></li><li><code>- élément de liste</code></li>"
    "<li><code>**gras**</code></li>"
    "<li><code>[texte du lien](https://…)</code>, ou <code>/…</code> pour une page du site</li>"
    "<li>" + f"{LIMITES['texte']:,}".replace(",", " ") + " caractères au plus.</li></ul></aside>"
)


def _adresse(identifiant: str, suite: str = "") -> str:
    return f"{RACINE}/{e(identifiant)}{suite}"


def _cache(session: Session, version: str | None = None) -> str:
    champs = f'<input type="hidden" name="csrf" value="{e(session.csrf)}">'
    if version is not None:
        champs += f'<input type="hidden" name="version" value="{e(version)}">'
    return champs


def _liens_aria(nom: str, erreurs: dict[str, str], aide: bool) -> str:
    ids = ([f"{nom}-aide"] if aide else []) + ([f"{nom}-erreur"] if nom in erreurs else [])
    return ((f' aria-describedby="{" ".join(ids)}"' if ids else "")
            + (' aria-invalid="true"' if nom in erreurs else ""))


def _erreur(nom: str, erreurs: dict[str, str]) -> str:
    return f'<p class="erreur" id="{nom}-erreur">{e(erreurs[nom])}</p>' if nom in erreurs else ""


def _ligne(nom: str, valeur: str, erreurs: dict[str, str], aide: str = "", attributs: str = "") -> str:
    indication = f'<p class="aide" id="{nom}-aide">{aide}</p>' if aide else ""
    return (f'<label for="{nom}">{INTITULES[nom]}</label>'
            f'<input id="{nom}" name="{nom}" value="{e(valeur)}" maxlength="{LIMITES[nom]}"'
            f"{_liens_aria(nom, erreurs, bool(aide))}{attributs}>{indication}{_erreur(nom, erreurs)}")


def _saisie(champs: dict[str, str]) -> Contenu:
    # Un formulaire envoie ses fins de ligne en CRLF : comptées ainsi, elles feraient
    # dépasser la limite à un texte qui la respecte. Le caractère nul n'entre pas en base.
    valeurs = {nom: champs.get(nom, "").replace("\r\n", "\n").replace("\x00", "") for nom in INTITULES}
    valeurs = {nom: v if nom == "texte" else v.strip() for nom, v in valeurs.items()}
    valeurs["adresse"] = valeurs["adresse"] or adresse_depuis(valeurs["titre"])
    return Contenu(**valeurs)


def _formulaire_de_texte(session: Session, action: str, version: str | None, contenu: Contenu,
                         erreurs: dict[str, str], adresse_figee: bool) -> str:
    auteurs = '<option value="">Choisir…</option>' + "".join(
        f'<option value="{e(a)}"{" selected" if a == contenu.auteur else ""}>{e(a)}</option>' for a in AUTEURS)
    aide_adresse = ("L’adresse ne change plus une fois l’article sorti." if adresse_figee else
                    "Vide, elle est proposée depuis le titre. Elle ne change plus une fois l’article sorti.")
    return (
        f'<form method="post" action="{action}" class="redaction">{_cache(session, version)}'
        + _ligne("titre", contenu.titre, erreurs)
        + _ligne("adresse", contenu.adresse, erreurs, aide_adresse, " readonly" if adresse_figee else "")
        + _ligne("resume", contenu.resume, erreurs, "Sert à la liste et à l’aperçu de partage.")
        + f'<label for="auteur">{INTITULES["auteur"]}</label><select id="auteur" name="auteur"'
        f'{_liens_aria("auteur", erreurs, False)}>{auteurs}</select>{_erreur("auteur", erreurs)}'
        # Pas de maxlength ici : le navigateur couperait en silence un texte collé trop long.
        f'<label for="texte">{INTITULES["texte"]}</label><div class="texte"><textarea id="texte" name="texte"'
        # Le premier saut de ligne d'un textarea est avalé par le navigateur : on lui en donne un.
        f'{_liens_aria("texte", erreurs, True)}>\n{e(contenu.texte)}</textarea>{SYNTAXE}</div>'
        f'{_erreur("texte", erreurs)}'
        + _ligne("alt", contenu.alt, erreurs, "Obligatoire si l’article a une image : ce qu’elle montre.")
        + _ligne("video", contenu.video, erreurs,
                 "Facultatif : adresse https:// de la publication (LinkedIn, Facebook, Instagram, TikTok ou YouTube).")
        + '<button type="submit">Enregistrer</button></form>'
    )


def _bouton(session: Session, article: Article, suite: str, libelle: str, champs: str = "") -> str:
    return (f'<form method="post" action="{_adresse(article.identifiant, suite)}">'
            f"{_cache(session, str(article.version))}{champs}<button type=\"submit\">{libelle}</button></form>")


def _actions(session: Session, article: Article, etat: Etat, erreurs: dict[str, str], quand: str) -> str:
    """Les gestes permis dans l'état de l'article ; le domaine refuse de toute façon les autres."""
    if etat is Etat.PUBLIE:
        gestes = _bouton(session, article, "/retirer", "Retirer du site")
    elif etat is Etat.RETIRE:
        gestes = _bouton(session, article, "/republier", "Republier")
    else:
        date = (f'<label for="quand">Date et heure de publication (heure de Paris)</label><input id="quand" name="quand" '
                f'type="datetime-local" required value="{e(quand)}"{_liens_aria("publie_le", erreurs, False)}>'
                f'{_erreur("publie_le", erreurs)}')
        gestes = (_bouton(session, article, "/publier", "Publier maintenant",
                          '<input type="hidden" name="quand" value="maintenant">')
                  + _bouton(session, article, "/publier", "Programmer", date))
        if etat is Etat.PROGRAMME:
            gestes += _bouton(session, article, "/deprogrammer", "Déprogrammer")
        gestes += f'<p><a href="{_adresse(article.identifiant, "/supprimer")}">Supprimer cet article…</a></p>'
    return ('<section class="gestes"><h2>Publication</h2>'
            '<p class="aide">Ces boutons portent sur le texte enregistré : enregistrez d’abord vos modifications.</p>'
            f"{gestes}</section>")


def _joint(article: Article, genre: str) -> str:
    """Le fichier déjà joint, vu depuis l'administration ; vide s'il n'y en a pas."""
    chemin = _adresse(article.identifiant, f"/fichiers/{genre}")
    if genre == "image" and article.image:
        return f'<img class="joint" src="{chemin}" alt="{e(article.contenu.alt)}">'
    if genre == "pdf" and article.pdf:
        return f'<p><a href="{chemin}">Télécharger le PDF</a></p>'
    return ""


def _fichiers(session: Session, article: Article, erreurs: dict[str, str]) -> str:
    blocs = ""
    for genre, (intitule, types, consigne, _, _) in FICHIERS.items():
        joint = _joint(article, genre)
        suite = f"/fichiers/{genre}"
        blocs += (
            f"<h3>{intitule}</h3>{joint}"
            + (_bouton(session, article, f"{suite}/enlever", "Enlever") if joint else "")
            # Le jeton avant le fichier : deux champs, un seul fichier.
            + f'<form method="post" enctype="multipart/form-data" action="{_adresse(article.identifiant, suite)}">'
            f'{_cache(session)}<label for="{genre}">{"Remplacer par" if joint else "Joindre"}</label>'
            f'<input id="{genre}" name="fichier" type="file" accept="{types}" required'
            f'{_liens_aria(genre, erreurs, True)}><button type="submit">Envoyer</button></form>'
            f'<p class="aide" id="{genre}-aide">{consigne}</p>{_erreur(genre, erreurs)}'
        )
    return ('<section class="gestes"><h2>Fichiers</h2>'
            '<p class="aide">Enregistrez d’abord vos modifications du texte : l’envoi d’un fichier recharge la page.</p>'
            f"{blocs}</section>")


def _situation(article: Article, etat: Etat) -> str:
    date = f", {affiche_paris(article.publie_le)} (heure de Paris)" if article.publie_le else ""
    return f"{ETATS[etat]}{date}"


def routes_articles_admin(service: ServiceArticles, connexion: ServiceConnexion, sessions: Sessions,
                          adresse: Callable[[Request], str], stats: str,
                          places: Places | None = None) -> APIRouter:
    routes = APIRouter()
    envois = places if places is not None else Places()

    def vers(chemin: str) -> Response:
        return entoure(RedirectResponse(chemin, status_code=status.HTTP_303_SEE_OTHER))

    def introuvable(session: Session) -> Response:
        return page("Article introuvable", f'<p>Cet article n’existe pas ou a été supprimé. <a href="{RACINE}">'
                    "Retour à la liste</a></p>", session, stats, code=404)

    def non_enregistre(titre: str, message: str, champs: dict[str, str], session: Session | None,
                       code: int) -> Response:
        """Un refus qui rend la saisie. `message` est du HTML écrit ici, jamais une valeur reçue."""
        copie = "".join(
            f'<label for="{nom}">{INTITULES[nom]}</label>'
            f'<textarea id="{nom}" readonly{" class=\"long\"" if nom == "texte" else ""}>\n{e(champs[nom])}</textarea>'
            for nom in INTITULES if champs.get(nom))
        if copie:
            copie = f'<h2>Votre saisie, à copier</h2><div class="redaction">{copie}</div>'
        return page(titre, f'<div class="alerte" role="alert"><p>{message}</p><p>Rien n’a été enregistré.</p></div>'
                    f"{copie}", session, stats, code=code)

    # --- lecture ---------------------------------------------------------------

    @routes.get(RACINE)
    def liste(requete: Request) -> Response:
        session = session_de(requete, sessions)
        if session is None:
            return refus_non_connecte(requete)
        try:
            articles = service.liste()
        except DepotIndisponible:
            return indisponible()
        lignes = "".join(
            f"<tr><td>{ETATS[service.etat(a)]}</td>"
            f'<td><a href="{_adresse(a.identifiant)}">{e(a.contenu.titre) or "(sans titre)"}</a></td>'
            f'<td>{e(affiche_paris(a.publie_le)) if a.publie_le else "—"}</td>'
            f'<td>{e(a.contenu.auteur) or "—"}</td></tr>' for a in articles
        ) or '<tr><td colspan="4">Aucun article.</td></tr>'
        return page("Articles", f'<p><a href="{RACINE}/nouveau">Nouvel article</a></p>'
                    '<table><thead><tr><th scope="col">État</th><th scope="col">Titre</th>'
                    '<th scope="col">Publication (heure de Paris)</th><th scope="col">Auteur</th></tr></thead>'
                    f"<tbody>{lignes}</tbody></table>", session, stats)

    def page_nouvel_article(session: Session, contenu: Contenu, erreurs: dict[str, str], code: int = 200) -> Response:
        return page("Nouvel article", _alerte(erreurs)
                    + _formulaire_de_texte(session, RACINE, None, contenu, erreurs, False), session, stats, code=code)

    @routes.get(f"{RACINE}/nouveau")
    def nouveau(requete: Request) -> Response:
        session = session_de(requete, sessions)
        if session is None:
            return refus_non_connecte(requete)
        return page_nouvel_article(session, Contenu("", "", "", "", "", "", ""), {})

    def _alerte(erreurs: dict[str, str]) -> str:
        if not erreurs:
            return ""
        message = erreurs.get("etat") or "La demande n’est pas acceptée : corrigez les points signalés."
        return f'<p class="alerte" role="alert">{e(message)}</p>'

    def page_d_edition(session: Session, article: Article, erreurs: dict[str, str], quand: str = "",
                       code: int = 200) -> Response:
        """L'article tel qu'il est enregistré, avec les gestes de publication."""
        etat = service.etat(article)
        if not quand and etat is Etat.PROGRAMME and article.publie_le:
            quand = saisie_paris(article.publie_le)
        contenu = (
            f'<p>{e(_situation(article, etat))}. <a href="{_adresse(article.identifiant, "/apercu")}">Aperçu</a> · '
            f'<a href="{RACINE}">Retour à la liste</a></p>{_alerte(erreurs)}'
            + _formulaire_de_texte(session, _adresse(article.identifiant), str(article.version), article.contenu,
                                   erreurs, etat in (Etat.PUBLIE, Etat.RETIRE))
            + _fichiers(session, article, erreurs)
            + _actions(session, article, etat, erreurs, quand)
        )
        return page(article.contenu.titre or "(sans titre)", contenu, session, stats, code=code)

    def ouvre(requete: Request, identifiant: str) -> tuple[Session, Article] | Response:
        session = session_de(requete, sessions)
        if session is None:
            return refus_non_connecte(requete)
        try:
            article = service.lis(identifiant)
        except DepotIndisponible:
            return indisponible()
        return (session, article) if article else introuvable(session)

    @routes.get(f"{RACINE}/{{identifiant}}")
    def edition(identifiant: str, requete: Request) -> Response:
        ouvert = ouvre(requete, identifiant)
        return ouvert if isinstance(ouvert, Response) else page_d_edition(*ouvert, {})

    @routes.get(f"{RACINE}/{{identifiant}}/apercu")
    def apercu(identifiant: str, requete: Request) -> Response:
        ouvert = ouvre(requete, identifiant)
        if isinstance(ouvert, Response):
            return ouvert
        session, article = ouvert
        c = article.contenu
        video = (f'<p><a href="{e(c.video)}" rel="noopener noreferrer">Voir la vidéo</a></p>') if c.video else ""
        return page(f"Aperçu : {c.titre or '(sans titre)'}",
                    f'<p>{e(_situation(article, service.etat(article)))}. '
                    f'<a href="{_adresse(article.identifiant)}">Retour à l’édition</a></p>'
                    f'<article class="apercu"><p class="aide">{e(c.auteur)}</p><p><strong>{e(c.resume)}</strong></p>'
                    f"{_joint(article, 'image')}{rendu(c.texte)}{_joint(article, 'pdf')}{video}</article>",
                    session, stats)

    @routes.get(f"{RACINE}/{{identifiant}}/supprimer")
    def confirmation(identifiant: str, requete: Request) -> Response:
        ouvert = ouvre(requete, identifiant)
        if isinstance(ouvert, Response):
            return ouvert
        session, article = ouvert
        return page("Supprimer cet article ?", f"<p>« {e(article.contenu.titre) or '(sans titre)'} » et ses fichiers "
                    "seront effacés définitivement.</p>"
                    + _bouton(session, article, "/supprimer", "Supprimer définitivement")
                    + f'<p><a href="{_adresse(article.identifiant)}">Annuler</a></p>', session, stats)

    @routes.get(f"{RACINE}/{{identifiant}}/fichiers/{{genre}}")
    def fichier_joint(identifiant: str, genre: str, requete: Request) -> Response:
        session = session_de(requete, sessions)
        if session is None:
            return refus_non_connecte(requete)
        try:
            fichier = service.fichier_admin(identifiant, genre)
        except DepotIndisponible:
            return indisponible()
        if fichier is None:
            return introuvable(session)
        occupe = page("Téléchargement en attente", "<p>Réessayez dans quelques secondes.</p>", session, stats, code=503)
        occupe.headers["Retry-After"] = "5"
        return ReponseFichier(fichier, envois, ENTETES, occupe)

    # --- écriture --------------------------------------------------------------

    async def lis_envoi(requete: Request) -> tuple[Session, dict[str, str]] | Response:
        session = session_de(requete, sessions)
        try:
            champs = await lis_formulaire(requete, TAILLE_TEXTE_MAX, CHAMPS_MAX)
        except FormulaireTropGros:
            return non_enregistre("Envoi trop volumineux", "Le texte dépasse la taille acceptée. Revenez à la page "
                                  "précédente pour le retrouver et le raccourcir.", {}, session, 413)
        if champs is None:
            return non_enregistre("Envoi illisible", "Le formulaire reçu n’est pas lisible.", {}, session, 400)
        reconnexion = f'<a href="{PREFIXE}/connexion">Se reconnecter</a>'
        if session is None:
            return non_enregistre("Session expirée", f"Votre session a expiré. {reconnexion}.", champs, None, 401)
        if not session.jeton_valide(champs.get("csrf", "")):
            return non_enregistre("Requête refusée", "La page a expiré. Rechargez-la et recommencez.",
                                  champs, session, 403)
        return session, champs

    async def execute(requete: Request, session: Session, champs: dict[str, str], identifiant: str,
                      evenement: str, action: Callable, *arguments: object) -> Article | None | Response:
        """Applique une écriture et la journalise ; les refus de saisie remontent à l'appelant."""
        try:
            article = await run_in_threadpool(action, *arguments)
        except ConflitDeVersion:
            return non_enregistre(
                "Article modifié entre-temps", "Cet article a changé depuis que vous l’avez ouvert. "
                f'<a href="{_adresse(identifiant)}">Ouvrir la version actuelle</a>.', champs, session, 409)
        except ArticleIntrouvable:
            return non_enregistre("Article introuvable", "Cet article n’existe pas ou a été supprimé.",
                                  champs, session, 404)
        except DepotIndisponible:
            return non_enregistre("Service indisponible", "La base ne répond pas. Réessayez dans un instant.",
                                  champs, session, 503)
        try:
            await run_in_threadpool(connexion.trace, evenement, "acceptée", adresse(requete),
                                    article.identifiant if article else identifiant,
                                    session.role.value if session.role else "")
        except DepotIndisponible:
            # L'écriture est faite : répondre « indisponible » ferait croire le contraire.
            journal.error("%s non journalisé : base indisponible", evenement)
        return article

    def _version(champs: dict[str, str]) -> int:
        version = champs.get("version", "")
        return int(version) if version.isascii() and version.isdigit() and len(version) <= 9 else -1

    @routes.post(RACINE)
    async def creation(requete: Request) -> Response:
        envoi = await lis_envoi(requete)
        if isinstance(envoi, Response):
            return envoi
        session, champs = envoi
        contenu = _saisie(champs)
        try:
            cree = await execute(requete, session, champs, "", "création d'article", service.cree, contenu)
        except (ArticleInvalide, AdresseDejaPrise) as refus:
            return page_nouvel_article(session, contenu, _erreurs(refus), code=422)
        return cree if isinstance(cree, Response) else vers(_adresse(cree.identifiant))

    def _erreurs(refus: Exception) -> dict[str, str]:
        if isinstance(refus, ArticleInvalide):
            return refus.erreurs
        return {"adresse": "Un autre article a déjà cette adresse."}

    @routes.post(f"{RACINE}/{{identifiant}}")
    async def enregistrement(identifiant: str, requete: Request) -> Response:
        envoi = await lis_envoi(requete)
        if isinstance(envoi, Response):
            return envoi
        session, champs = envoi
        contenu = _saisie(champs)
        try:
            ecrit = await execute(requete, session, champs, identifiant, "modification d'article",
                                  service.modifie, identifiant, _version(champs), contenu)
        except (ArticleInvalide, AdresseDejaPrise) as refus:
            erreurs = _erreurs(refus)
            # La version reste celle de la saisie, et les gestes de publication disparaissent :
            # ils porteraient sur le texte enregistré, pas sur celui que cette page montre.
            return page("Article non enregistré", _alerte(erreurs) + _formulaire_de_texte(
                session, _adresse(identifiant), champs.get("version", ""), contenu, erreurs, False),
                session, stats, code=422)
        return ecrit if isinstance(ecrit, Response) else vers(_adresse(identifiant))

    async def refuse(requete: Request, identifiant: str, erreurs: dict[str, str], quand: str = "") -> Response:
        """L'article enregistré, avec les motifs du refus."""
        ouvert = await run_in_threadpool(ouvre, requete, identifiant)
        return ouvert if isinstance(ouvert, Response) else page_d_edition(*ouvert, erreurs, quand, 422)

    async def transition(requete: Request, identifiant: str, evenement: str, action: Callable,
                         quand: bool = False) -> Response:
        envoi = await lis_envoi(requete)
        if isinstance(envoi, Response):
            return envoi
        session, champs = envoi
        saisie = champs.get("quand", "") if quand else ""
        try:
            arguments: list[object] = [identifiant, _version(champs)]
            if quand:
                immediate = saisie == "maintenant"
                evenement = "publication d'article" if immediate else evenement
                arguments.append(None if immediate else instant_paris(saisie))
            fait = await execute(requete, session, champs, identifiant, evenement, action, *arguments)
        except ArticleInvalide as refus:
            return await refuse(requete, identifiant, refus.erreurs, saisie)
        if isinstance(fait, Response):
            return fait
        # Une suppression ne rend pas d'article : il ne reste que la liste.
        return vers(_adresse(identifiant) if fait else RACINE)

    @routes.post(f"{RACINE}/{{identifiant}}/publier")
    async def publier(identifiant: str, requete: Request) -> Response:
        return await transition(requete, identifiant, "programmation d'article", service.publie, quand=True)

    @routes.post(f"{RACINE}/{{identifiant}}/deprogrammer")
    async def deprogrammer(identifiant: str, requete: Request) -> Response:
        return await transition(requete, identifiant, "déprogrammation d'article", service.deprogramme)

    @routes.post(f"{RACINE}/{{identifiant}}/retirer")
    async def retirer(identifiant: str, requete: Request) -> Response:
        return await transition(requete, identifiant, "retrait d'article", service.retire)

    @routes.post(f"{RACINE}/{{identifiant}}/republier")
    async def republier(identifiant: str, requete: Request) -> Response:
        return await transition(requete, identifiant, "republication d'article", service.republie)

    @routes.post(f"{RACINE}/{{identifiant}}/supprimer")
    async def supprimer(identifiant: str, requete: Request) -> Response:
        return await transition(requete, identifiant, "suppression d'article", service.supprime)

    # --- fichiers --------------------------------------------------------------

    async def lis_fichier(requete: Request, session: Session) -> bytes | Response:
        """Le fichier envoyé. La taille annoncée est contrôlée avant de lire un seul octet."""
        def refus(titre: str, message: str, code: int) -> Response:
            return non_enregistre(titre, message, {}, session, code)

        longueur = requete.headers.get("content-length", "")
        if not (longueur.isascii() and longueur.isdigit()):
            return refus("Envoi refusé", "La taille de l’envoi n’est pas annoncée.", 411)
        if len(longueur) > 12 or int(longueur) > TAILLE_ENVOI_MAX:
            return refus("Fichier trop volumineux", f"L’envoi dépasse {TAILLE_ENVOI_MAX // MIO} Mio.", 413)
        illisible = "L’envoi reçu n’est pas lisible. Choisissez de nouveau le fichier."
        if not requete.headers.get("content-type", "").lower().startswith("multipart/form-data"):
            return refus("Envoi illisible", illisible, 400)
        try:
            # Le contexte referme le fichier temporaire, même en cas de refus.
            async with requete.form(max_files=1, max_fields=1, max_part_size=1024) as formulaire:
                if not session.jeton_valide(str(formulaire.get("csrf", ""))):
                    return refus("Requête refusée", "La page a expiré. Rechargez-la et recommencez.", 403)
                fichier = formulaire.get("fichier")
                if not isinstance(fichier, UploadFile):
                    return refus("Envoi illisible", illisible, 400)
                return await fichier.read()
        except HTTPException:
            return refus("Envoi illisible", illisible, 400)

    @routes.post(f"{RACINE}/{{identifiant}}/fichiers/{{genre}}")
    async def depot(identifiant: str, genre: str, requete: Request) -> Response:
        session = session_de(requete, sessions)
        if session is None:
            # Avant toute lecture : un visiteur anonyme ne fait pas traiter un gros envoi.
            return non_enregistre("Session expirée", "Votre session a expiré. "
                                  f'<a href="{PREFIXE}/connexion">Se reconnecter</a>, puis choisir de nouveau '
                                  "le fichier.", {}, None, 401)
        if genre not in GENRES:
            return introuvable(session)
        octets = await lis_fichier(requete, session)
        if isinstance(octets, Response):
            return octets
        try:
            fait = await execute(requete, session, {}, identifiant, FICHIERS[genre][3],
                                 service.depose, identifiant, genre, octets)
        except FichierRefuse as refus:
            return await refuse(requete, identifiant, {genre: str(refus)})
        except ArticleInvalide as refus:
            return await refuse(requete, identifiant, refus.erreurs)
        except PlaceEpuisee:
            return await refuse(requete, identifiant, {genre: (
                f"Les fichiers des articles occupent déjà les {TOTAL_MAX // MIO} Mio prévus : "
                "enlevez un fichier d’un autre article, puis recommencez.")})
        return fait if isinstance(fait, Response) else vers(_adresse(identifiant))

    @routes.post(f"{RACINE}/{{identifiant}}/fichiers/{{genre}}/enlever")
    async def enlevement(identifiant: str, genre: str, requete: Request) -> Response:
        envoi = await lis_envoi(requete)
        if isinstance(envoi, Response):
            return envoi
        session, _ = envoi
        if genre not in GENRES:
            return introuvable(session)
        fait = await execute(requete, session, {}, identifiant, FICHIERS[genre][4],
                             service.enleve, identifiant, genre)
        return fait if isinstance(fait, Response) else vers(_adresse(identifiant))

    return routes
