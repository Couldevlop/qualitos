"""Les pages d'administration : HTML rendu au serveur, sans aucun script.

Pas une ligne de JavaScript, pas un attribut `style` : la politique de contenu
de ces pages interdit les deux (`default-src 'none'`), et des formulaires HTML
suffisent à lister, filtrer, annoter et exporter. Seules les pages de rédaction
des articles portent un script, sous leur propre politique (articles/web_editeur.py).

Tout ce qui vient d'une demande a été saisi par un inconnu sur une page
publique : chaque valeur affichée passe par `html.escape`, sans exception. C'est
la menace principale de cette page — un prospect fictif qui écrirait du HTML
dans son nom pour qu'il s'exécute chez l'administrateur.
"""

from __future__ import annotations

import functools
import html
import inspect
import logging
import urllib.parse
from datetime import datetime
from pathlib import Path
from typing import Callable

from fastapi import APIRouter, Request, Response, status
from fastapi.responses import HTMLResponse, RedirectResponse
from starlette.concurrency import run_in_threadpool

from ..devis.application import ServiceDevis, filtre_depuis
from ..devis.domaine import ALERTES, OFFRES, STATUTS, Filtre, IssueAlerte, TransitionInvalide
from ..erreurs import DepotIndisponible
from .application import Issue, ServiceConnexion, Sessions
from .domaine import Role, Session

journal = logging.getLogger("site-contact.admin")

PREFIXE = "/api/contact/admin"
# __Host- : le navigateur n'accepte ce cookie que Secure, sans Domain et sur
# Path=/. Il ne peut donc ni être posé par un sous-domaine, ni fuir en clair.
COOKIE = "__Host-qos_admin"
TAILLE_FORMULAIRE_MAX = 8 * 1024
FEUILLE = (Path(__file__).parent / "admin.css").read_text(encoding="utf-8")

ENTETES = {
    "Cache-Control": "no-store",
    "Pragma": "no-cache",
    "X-Robots-Tag": "noindex, nofollow",
    "X-Frame-Options": "DENY",
    "X-Content-Type-Options": "nosniff",
    "Referrer-Policy": "no-referrer",
    "Cross-Origin-Opener-Policy": "same-origin",
    "Permissions-Policy": "camera=(), microphone=(), geolocation=()",
    "Content-Security-Policy": ("default-src 'none'; style-src 'self'; img-src 'self'; "
                                "form-action 'self'; frame-ancestors 'none'; base-uri 'none'"),
}


def e(valeur: object) -> str:
    return html.escape("" if valeur is None else str(valeur), quote=True)


def entoure(reponse: Response) -> Response:
    for cle, valeur in ENTETES.items():
        reponse.headers[cle] = valeur
    return reponse


def _pose_cookie(reponse: Response, session: Session) -> None:
    reponse.set_cookie(COOKIE, session.identifiant, path="/", secure=True, httponly=True,
                       samesite="strict")


def page(titre: str, contenu: str, session: Session | None = None, stats: str = "",
          code: int = 200, tete: str = "", titre_visible: bool = True) -> Response:
    """Une page d'administration ; `tete` est du HTML écrit ici, placé avant la feuille de l'administration."""
    navigation = ""
    if session is not None:
        if session.role is Role.REDACTION:
            liens = f'<a href="{PREFIXE}/articles">Articles</a>'
        else:
            lien_stats = (f'<a href="{e(stats)}" rel="noopener noreferrer" target="_blank">'
                          "Audience du site (Umami)</a>") if stats else ""
            liens = (f'<a href="{PREFIXE}/">Demandes de devis</a><a href="{PREFIXE}/articles">Articles</a>'
                     f'<a href="{PREFIXE}/journal">Journal</a>{lien_stats}')
        navigation = (
            f'<nav aria-label="Administration">{liens}'
            f'<form method="post" action="{PREFIXE}/deconnexion">'
            f'<input type="hidden" name="csrf" value="{e(session.csrf)}">'
            '<button type="submit">Se déconnecter</button></form></nav>'
        )
    corps = (
        '<!doctype html><html lang="fr"><head><meta charset="utf-8">'
        '<meta name="viewport" content="width=device-width, initial-scale=1">'
        '<meta name="robots" content="noindex, nofollow">'
        f"<title>{e(titre)} — administration qualitos.fr</title>"
        f'{tete}<link rel="stylesheet" href="{PREFIXE}/admin.css"></head><body>'
        f'<header><p class="marque">QualitOS — administration du site</p>{navigation}</header>'
        f'<main>{f"<h1>{e(titre)}</h1>" if titre_visible else ""}{contenu}</main></body></html>'
    )
    return entoure(HTMLResponse(corps, status_code=code))


def _options(table: dict[str, str], choisi: str, vide: str) -> str:
    options = [f'<option value="">{e(vide)}</option>'] if vide else []
    for cle, intitule in table.items():
        selection = " selected" if cle == choisi else ""
        options.append(f'<option value="{e(cle)}"{selection}>{e(intitule)}</option>')
    return "".join(options)


def _date(instant: datetime) -> str:
    return instant.strftime("%d/%m/%Y %H:%M UTC")


def _alerte_courte(issue: IssueAlerte) -> str:
    """La cellule de la liste : l'état en toutes lettres, la couleur ne fait que le souligner."""
    return f'<span class="issue issue-{e(issue.etat)}">{e(ALERTES[issue.etat])}</span>'


def _alerte_detail(issue: IssueAlerte) -> str:
    if issue.etat == "envoyee" and issue.le is not None:
        return f'<p class="issue-ligne">Courriel d’alerte : envoyé le {e(_date(issue.le))}.</p>'
    if issue.etat == "echec" and issue.le is not None:
        return ('<div class="alerte"><p>Courriel d’alerte non parti '
                f'(le {e(_date(issue.le))}) : {e(issue.raison)}.</p>'
                '<p>L’équipe n’a pas été prévenue de cette demande par courriel.</p></div>')
    return '<p class="issue-ligne">Courriel d’alerte : issue inconnue (non enregistrée).</p>'


class FormulaireTropGros(ValueError):
    """Le corps dépasse la borne du formulaire ; la lecture s'est arrêtée là."""


async def lis_formulaire(requete: Request, taille_max: int, champs_max: int) -> dict[str, str] | None:
    """Les champs du formulaire, ou None s'il est illisible.

    La lecture cesse à la borne : un corps énorme n'est jamais gardé en mémoire.
    """
    brut = bytearray()
    async for morceau in requete.stream():
        brut += morceau
        if len(brut) > taille_max:
            raise FormulaireTropGros(taille_max)
    try:
        champs = urllib.parse.parse_qs(brut.decode("utf-8"), keep_blank_values=True,
                                       max_num_fields=champs_max, strict_parsing=False)
    except (UnicodeDecodeError, ValueError):
        return None
    return {cle: valeurs[0] for cle, valeurs in champs.items()}


async def _formulaire(requete: Request) -> dict[str, str] | None:
    try:
        return await lis_formulaire(requete, TAILLE_FORMULAIRE_MAX, 10)
    except FormulaireTropGros:
        return None


def session_de(requete: Request, sessions: Sessions) -> Session | None:
    return sessions.trouve(requete.cookies.get(COOKIE), authentifiee=True)


def refus_non_connecte(requete: Request) -> Response:
    if requete.method == "GET":
        return entoure(RedirectResponse(f"{PREFIXE}/connexion", status_code=status.HTTP_303_SEE_OTHER))
    return page("Session expirée", '<p>Votre session a expiré. '
                f'<a href="{PREFIXE}/connexion">Se reconnecter</a>.</p>', code=401)


def refus_csrf() -> Response:
    return page("Requête refusée", "<p>La page a expiré. Rechargez-la et recommencez.</p>", code=403)


def indisponible() -> Response:
    return page("Service indisponible", "<p>La base ne répond pas. Réessayez dans un instant.</p>", code=503)


def _accueil(role: Role | None) -> str:
    return f"{PREFIXE}/articles" if role is Role.REDACTION else f"{PREFIXE}/"


def routes_admin(connexion: ServiceConnexion, sessions: Sessions, devis: ServiceDevis,
                 adresse: Callable[[Request], str], stats: str) -> APIRouter:
    routes = APIRouter()

    def reserve_aux_devis(gestionnaire):
        """Réserve une route au rôle qui voit les devis, AVANT tout le reste.

        Un seul endroit décide : le gestionnaire n'est pas appelé, donc ni la
        base ni le jeton CSRF ne sont touchés pour un compte qui n'a pas ce
        droit, et sa réponse ne dit rien d'une demande qui existerait ou non.
        Sans session, le refus reste celui d'avant (303 en lecture, 401 en écriture).
        """
        def barrage(requete: Request) -> Response | None:
            session = session_de(requete, sessions)
            if session is None:
                return refus_non_connecte(requete)
            if session.role is None or not session.role.voit_les_devis:
                return page("Accès refusé", "<p>Ce compte n’a pas accès à cette page.</p>",
                             session, stats, code=status.HTTP_403_FORBIDDEN)
            # Transmise au gestionnaire : une seule lecture de la session, donc
            # pas de fenêtre où elle expirerait entre le contrôle et l'usage.
            requete.state.session = session
            return None

        if inspect.iscoroutinefunction(gestionnaire):
            @functools.wraps(gestionnaire)
            async def garde_async(*args, **kwargs):
                return barrage(kwargs["requete"]) or await gestionnaire(*args, **kwargs)
            return garde_async

        @functools.wraps(gestionnaire)
        def garde(*args, **kwargs):
            return barrage(kwargs["requete"]) or gestionnaire(*args, **kwargs)
        return garde

    # --- connexion -----------------------------------------------------------

    def page_connexion(session: Session, message: str = "", code: int = 200) -> Response:
        alerte = f'<p class="alerte" role="alert">{e(message)}</p>' if message else ""
        contenu = (
            f'{alerte}<form method="post" action="{PREFIXE}/connexion" class="connexion">'
            f'<input type="hidden" name="csrf" value="{e(session.csrf)}">'
            '<label for="identifiant">Identifiant</label>'
            '<input id="identifiant" name="identifiant" autocomplete="username" required maxlength="120">'
            '<label for="mot_de_passe">Mot de passe</label>'
            '<input id="mot_de_passe" name="mot_de_passe" type="password" '
            'autocomplete="current-password" required maxlength="1024">'
            '<label for="code">Code à usage unique (application d’authentification)</label>'
            '<input id="code" name="code" inputmode="numeric" autocomplete="one-time-code" '
            'pattern="[0-9]{6}" required maxlength="6">'
            '<button type="submit">Se connecter</button></form>'
        )
        reponse = page("Connexion", contenu, code=code)
        _pose_cookie(reponse, session)
        return reponse

    @routes.get(f"{PREFIXE}/connexion")
    def connexion_affichee(requete: Request) -> Response:
        deja = session_de(requete, sessions)
        if deja:
            return entoure(RedirectResponse(_accueil(deja.role), status_code=status.HTTP_303_SEE_OTHER))
        return page_connexion(sessions.anonyme())

    @routes.post(f"{PREFIXE}/connexion")
    async def connexion_envoyee(requete: Request) -> Response:
        anonyme = sessions.trouve(requete.cookies.get(COOKIE), authentifiee=False)
        champs = await _formulaire(requete)
        if anonyme is None or champs is None or not anonyme.jeton_valide(champs.get("csrf", "")):
            return refus_csrf()
        try:
            issue, role = await run_in_threadpool(
                connexion.connecte, champs.get("identifiant", "")[:120],
                champs.get("mot_de_passe", "")[:1024], champs.get("code", "")[:12], adresse(requete))
        except DepotIndisponible:
            return indisponible()
        if issue is Issue.VERROUILLEE:
            return page_connexion(sessions.anonyme(), "Trop de tentatives. Réessayez plus tard.", 429)
        if issue is Issue.REFUSEE:
            return page_connexion(sessions.anonyme(), "Identifiant, mot de passe ou code incorrect.", 401)
        session = sessions.ouvre(anonyme.identifiant, role)
        reponse = entoure(RedirectResponse(_accueil(role), status_code=status.HTTP_303_SEE_OTHER))
        _pose_cookie(reponse, session)
        return reponse

    @routes.post(f"{PREFIXE}/deconnexion")
    async def deconnexion(requete: Request) -> Response:
        session = session_de(requete, sessions)
        if session is None:
            return refus_non_connecte(requete)
        champs = await _formulaire(requete)
        if champs is None or not session.jeton_valide(champs.get("csrf", "")):
            return refus_csrf()
        sessions.ferme(session.identifiant)
        try:
            await run_in_threadpool(connexion.trace, "déconnexion", "acceptée", adresse(requete),
                                     compte=session.role.value)
        except DepotIndisponible:
            journal.error("déconnexion non journalisée : base indisponible")
        reponse = entoure(RedirectResponse(f"{PREFIXE}/connexion", status_code=status.HTTP_303_SEE_OTHER))
        reponse.delete_cookie(COOKIE, path="/", secure=True, httponly=True, samesite="strict")
        return reponse

    @routes.get(f"{PREFIXE}/admin.css")
    def feuille() -> Response:
        reponse = Response(FEUILLE, media_type="text/css")
        return entoure(reponse)

    # --- demandes ------------------------------------------------------------

    def lire_filtre(requete: Request) -> Filtre:
        q = requete.query_params
        return filtre_depuis(q.get("statut", ""), q.get("offre", ""), q.get("du", ""), q.get("au", ""))

    @routes.get(f"{PREFIXE}/")
    @reserve_aux_devis
    def liste(requete: Request) -> Response:
        session: Session = requete.state.session
        filtre = lire_filtre(requete)
        try:
            dossiers = devis.liste(filtre)
        except DepotIndisponible:
            return indisponible()
        q = requete.query_params
        lignes = "".join(
            ('<tr class="echec">' if d.alerte.etat == "echec" else "<tr>")
            + f"<td>{e(_date(d.recue_le))}</td>"
            f'<td><a href="{PREFIXE}/demandes/{e(d.identifiant)}">{e(d.demande.organisation)}</a></td>'
            f"<td>{e(d.demande.nom)}</td><td>{e(OFFRES[d.demande.offre])}</td>"
            f"<td>{e(STATUTS[d.statut])}</td><td>{_alerte_courte(d.alerte)}</td></tr>"
            for d in dossiers
        ) or '<tr><td colspan="6">Aucune demande pour ces critères.</td></tr>'
        recherche = urllib.parse.urlencode({k: q.get(k, "") for k in ("statut", "offre", "du", "au")})
        contenu = (
            f'<form method="get" action="{PREFIXE}/" class="filtres">'
            f'<label for="statut">Statut</label><select id="statut" name="statut">'
            f'{_options(STATUTS, filtre.statut, "Tous")}</select>'
            f'<label for="offre">Offre</label><select id="offre" name="offre">'
            f'{_options(OFFRES, filtre.offre, "Toutes")}</select>'
            f'<label for="du">Reçues du</label><input id="du" name="du" type="date" value="{e(q.get("du", ""))}">'
            f'<label for="au">au</label><input id="au" name="au" type="date" value="{e(q.get("au", ""))}">'
            '<button type="submit">Filtrer</button></form>'
            f'<p>{len(dossiers)} demande(s), les plus récentes d’abord. '
            f'<a href="{PREFIXE}/export.csv?{e(recherche)}">Exporter en CSV</a></p>'
            '<table><thead><tr><th scope="col">Reçue le</th><th scope="col">Organisation</th>'
            '<th scope="col">Contact</th><th scope="col">Offre</th><th scope="col">Statut</th>'
            '<th scope="col">Courriel d’alerte</th></tr></thead>'
            f"<tbody>{lignes}</tbody></table>"
        )
        return page("Demandes de devis", contenu, session, stats)

    @routes.get(f"{PREFIXE}/demandes/{{identifiant}}")
    @reserve_aux_devis
    def detail(identifiant: str, requete: Request) -> Response:
        session: Session = requete.state.session
        try:
            dossier = devis.lis(identifiant)
        except DepotIndisponible:
            return indisponible()
        if dossier is None:
            return page("Demande introuvable", "<p>Cette demande n’existe pas ou a été effacée.</p>",
                         session, stats, code=404)
        blocs = []
        for titre, lignes in dossier.demande.sections():
            definitions = "".join(f"<dt>{e(i)}</dt><dd>{e(v) or '—'}</dd>" for i, v in lignes)
            blocs.append(f"<section><h2>{e(titre)}</h2><dl>{definitions}</dl></section>")
        alerte = ""
        if dossier.demande.soupcons:
            motifs = "".join(f"<li>{e(m)}</li>" for m in dossier.demande.soupcons)
            alerte = f'<div class="alerte"><p>À vérifier avant de répondre :</p><ul>{motifs}</ul></div>'
        contenu = (
            f'<p>Reçue le {e(_date(dossier.recue_le))}. <a href="{PREFIXE}/">Retour à la liste</a></p>'
            f'{_alerte_detail(dossier.alerte)}{alerte}<form method="post" action="{PREFIXE}/demandes/{e(dossier.identifiant)}" class="suivi">'
            f'<input type="hidden" name="csrf" value="{e(session.csrf)}">'
            f'<label for="statut">Statut</label><select id="statut" name="statut">'
            f'{_options(STATUTS, dossier.statut, "")}</select>'
            f'<label for="note">Note interne</label><textarea id="note" name="note" maxlength="4000">'
            f'{e(dossier.note)}</textarea><button type="submit">Enregistrer</button></form>'
            + "".join(blocs)
        )
        return page(dossier.demande.organisation, contenu, session, stats)

    @routes.post(f"{PREFIXE}/demandes/{{identifiant}}")
    @reserve_aux_devis
    async def suivi(identifiant: str, requete: Request) -> Response:
        session: Session = requete.state.session
        champs = await _formulaire(requete)
        if champs is None or not session.jeton_valide(champs.get("csrf", "")):
            return refus_csrf()
        statut, note = champs.get("statut", ""), champs.get("note", "").replace("\r\n", "\n")
        try:
            trouve = await run_in_threadpool(devis.suis, identifiant, statut, note)
        except TransitionInvalide:
            return page("Modification refusée", "<p>Statut inconnu ou note trop longue.</p>",
                         session, stats, code=422)
        except DepotIndisponible:
            return indisponible()
        if not trouve:
            return page("Demande introuvable", "<p>Cette demande n’existe pas ou a été effacée.</p>",
                         session, stats, code=404)
        await run_in_threadpool(connexion.trace, "suivi de demande", statut, adresse(requete), identifiant,
                                     session.role.value)
        return entoure(RedirectResponse(f"{PREFIXE}/demandes/{identifiant}",
                                         status_code=status.HTTP_303_SEE_OTHER))

    @routes.get(f"{PREFIXE}/export.csv")
    @reserve_aux_devis
    def export(requete: Request) -> Response:
        session: Session = requete.state.session
        try:
            texte, nombre = devis.export_csv(lire_filtre(requete))
            connexion.trace("export CSV", f"{nombre} demande(s)", adresse(requete),
                            compte=session.role.value)
        except DepotIndisponible:
            return indisponible()
        reponse = Response(texte, media_type="text/csv; charset=utf-8")
        reponse.headers["Content-Disposition"] = 'attachment; filename="demandes-de-devis.csv"'
        return entoure(reponse)

    @routes.get(f"{PREFIXE}/journal")
    @reserve_aux_devis
    def journal_admin(requete: Request) -> Response:
        session: Session = requete.state.session
        try:
            entrees = connexion.journal()
        except DepotIndisponible:
            return indisponible()
        lignes = "".join(
            f"<tr><td>{e(_date(x.instant))}</td><td>{e(x.evenement)}</td><td>{e(x.resultat)}</td>"
            f"<td>{e(x.adresse)}</td><td>{e(x.objet)}</td><td>{e(x.compte)}</td></tr>" for x in entrees
        ) or '<tr><td colspan="6">Journal vide.</td></tr>'
        contenu = (
            "<p>Les 200 derniers événements : connexions réussies et refusées, modifications, exports. "
            "L’adresse est tronquée au réseau.</p>"
            '<table><thead><tr><th scope="col">Quand</th><th scope="col">Événement</th>'
            '<th scope="col">Résultat</th><th scope="col">Réseau</th><th scope="col">Objet</th>'
            '<th scope="col">Compte</th></tr></thead>'
            f"<tbody>{lignes}</tbody></table>"
        )
        return page("Journal de l’administration", contenu, session, stats)

    return routes
