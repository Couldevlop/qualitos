"""La route publique du questionnaire de devis.

Mêmes protections, dans le même ordre, que la demande de démonstration (voir
`api.py`) : débit par adresse, taille, piège à robots, jeton daté, validation,
plafond du service. Seule la fin diffère : la demande est conservée avant
d'être envoyée.
"""

from __future__ import annotations

import json
import logging
from typing import Callable

from fastapi import APIRouter, Request, Response, status
from fastapi.responses import JSONResponse
from starlette.concurrency import run_in_threadpool

from ..courriel import EnvoiImpossible
from ..debit import Debit, DebitGlobal
from ..jeton import JetonRefuse, Jetons
from .application import ServiceDevis
from .domaine import DemandeDevis, DevisInvalide

journal = logging.getLogger("site-contact.devis")

TAILLE_MAX_OCTETS = 32 * 1024
INDISPONIBLE = ("Le questionnaire de devis est momentanément indisponible. "
                "Écrivez directement à contact@qualitos.fr.")


def _reponse(message: str, code: int, **extra: str) -> JSONResponse:
    return JSONResponse({"message": message, **extra}, status_code=code)


def routes_devis(service: ServiceDevis | None, compteur: Debit, plafond: DebitGlobal,
                 sceau: Jetons, adresse: Callable[[Request], str]) -> APIRouter:
    routes = APIRouter()

    @routes.post("/api/contact/devis")
    async def recevoir(requete: Request) -> Response:
        if service is None:
            return _reponse(INDISPONIBLE, status.HTTP_503_SERVICE_UNAVAILABLE)
        if not compteur.accepte(adresse(requete)):
            return _reponse("Trop de demandes depuis cette connexion. Réessayez dans une heure, "
                            "ou écrivez directement à contact@qualitos.fr.",
                            status.HTTP_429_TOO_MANY_REQUESTS)

        brut = await requete.body()
        if len(brut) > TAILLE_MAX_OCTETS:
            return _reponse("Demande trop volumineuse.", status.HTTP_413_CONTENT_TOO_LARGE)
        try:
            donnees = json.loads(brut or b"{}")
        except ValueError:
            return _reponse("Demande illisible.", status.HTTP_400_BAD_REQUEST)
        if not isinstance(donnees, dict):
            return _reponse("Demande illisible.", status.HTTP_400_BAD_REQUEST)

        if str(donnees.get("piege", "") or "").strip():
            journal.info("devis ignoré : piège à robots rempli")
            return _reponse("Demande reçue.", status.HTTP_202_ACCEPTED)

        try:
            sceau.verifie(str(donnees.get("jeton", "") or ""))
        except JetonRefuse as refus:
            journal.info("devis refusé : %s", refus.raison)
            message = (f"Demande non acceptée ({refus.raison}). Vos réponses sont conservées "
                       "dans la page : réessayez, ou écrivez à contact@qualitos.fr."
                       if refus.rechargeable else
                       "Demande non acceptée. Réessayez dans un instant, "
                       "ou écrivez à contact@qualitos.fr.")
            return _reponse(message, status.HTTP_400_BAD_REQUEST)

        try:
            demande = DemandeDevis.depuis(donnees)
        except DevisInvalide as refus:
            return _reponse(f"Champ « {refus.champ} » : {refus.raison}.",
                            status.HTTP_422_UNPROCESSABLE_CONTENT, champ=refus.champ)

        if not plafond.accepte():
            journal.warning("plafond global atteint : devis refusé")
            return _reponse("Le formulaire reçoit trop de demandes en ce moment. "
                            "Écrivez directement à contact@qualitos.fr.",
                            status.HTTP_429_TOO_MANY_REQUESTS)

        try:
            identifiant = await run_in_threadpool(service.recois, demande)
        except EnvoiImpossible:
            journal.error("devis ni enregistré ni envoyé")
            return _reponse("L'envoi n'a pas abouti. Écrivez directement à contact@qualitos.fr.",
                            status.HTTP_502_BAD_GATEWAY)

        # Aucune donnée du prospect au journal (§22-9) : un fait, un compte.
        journal.info("devis reçu%s, %d point(s) à vérifier",
                     "" if identifiant else " (non conservé)", len(demande.soupcons))
        return _reponse("Demande reçue.", status.HTTP_202_ACCEPTED)

    return routes
