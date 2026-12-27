"""Servir l'image ou le PDF d'un article par morceaux, à un nombre borné de visiteurs à la fois.

Le service tient dans 256 Mio et un seul processus, qui répond aussi au formulaire
de démonstration. Une place est prise avant l'envoi et rendue à la fin, visiteur
parti ou non. L'attente d'une place est asynchrone : elle ne retient aucun fil.
"""

from __future__ import annotations

import asyncio
from typing import AsyncIterator, Mapping

import anyio
from fastapi import Response
from fastapi.responses import StreamingResponse
from starlette.types import Receive, Scope, Send

from .domaine import Fichier

ENVOIS_SIMULTANES = 16
ATTENTE_S = 5.0
# Les tranches se lisent sur leurs propres fils : ceux du service restent à la
# sonde de vitalité et aux formulaires.
LECTURES_SIMULTANEES = 8


class Places:
    def __init__(self, nombre: int = ENVOIS_SIMULTANES, attente_s: float = ATTENTE_S) -> None:
        self._libres = asyncio.Semaphore(nombre)
        self._attente_s = attente_s
        self.lectures = anyio.CapacityLimiter(LECTURES_SIMULTANEES)

    async def prend(self) -> bool:
        try:
            async with asyncio.timeout(self._attente_s):
                await self._libres.acquire()
        except TimeoutError:
            return False
        return True

    def rend(self) -> None:
        self._libres.release()


class ReponseFichier(Response):
    """L'envoi d'un fichier sous une place ; sans place libre à temps, la réponse `occupe`."""

    def __init__(self, fichier: Fichier, places: Places, entetes: Mapping[str, str], occupe: Response) -> None:
        # Le type et le nom viennent du serveur. Un PDF se télécharge, il ne s'ouvre pas dans la page.
        disposition = ({"Content-Disposition": f'attachment; filename="{fichier.nom}"'}
                       if fichier.type_mime == "application/pdf" else {})
        super().__init__(headers={**entetes, **disposition, "Content-Type": fichier.type_mime,
                                  "Content-Length": str(fichier.taille), "X-Content-Type-Options": "nosniff"})
        self._fichier = fichier
        self._places = places
        self._occupe = occupe

    async def _tranches(self) -> AsyncIterator[bytes]:
        morceaux = self._fichier.morceaux()
        while (morceau := await anyio.to_thread.run_sync(
                next, morceaux, None, limiter=self._places.lectures)) is not None:
            yield morceau

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["method"] == "HEAD":
            await super().__call__(scope, receive, send)
            return
        if not await self._places.prend():
            await self._occupe(scope, receive, send)
            return
        try:
            await StreamingResponse(self._tranches(), headers=dict(self.headers))(scope, receive, send)
        finally:
            self._places.rend()
