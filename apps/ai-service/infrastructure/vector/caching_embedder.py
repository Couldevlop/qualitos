"""Garde en mémoire les vecteurs de textes déjà calculés (ADR 0181).

Les exigences d'une norme ne changent pas d'un dépôt de preuve à l'autre, et les
vectoriser prend une quinzaine de secondes sur processeur pour les 42 de
l'ISO 9001. Seule l'empreinte du texte sert de clé : le texte n'est pas conservé.
"""
from __future__ import annotations

import hashlib
from collections import OrderedDict
from threading import Lock

from domain.port.embedder import Embedder

#: 1024 nombres par vecteur : 2000 entrées couvrent largement le catalogue publié.
DEFAULT_CAPACITY = 2000


class CachingEmbedder(Embedder):
    """Décore un embedder d'un cache borné, le moins récemment utilisé sortant d'abord."""

    def __init__(self, inner: Embedder, capacity: int = DEFAULT_CAPACITY) -> None:
        self._inner = inner
        self._capacity = capacity
        self._vectors: OrderedDict[str, list[float]] = OrderedDict()
        self._lock = Lock()

    def embed(self, texts: list[str]) -> list[list[float]]:
        keys = [hashlib.sha256(t.encode("utf-8")).hexdigest() for t in texts]
        found: dict[str, list[float]] = {}
        with self._lock:
            for key in keys:
                if key in self._vectors:
                    self._vectors.move_to_end(key)
                    found[key] = self._vectors[key]
        missing = {k: t for k, t in zip(keys, texts, strict=True) if k not in found}
        if missing:
            # Hors du verrou : le calcul dure, et ne doit pas bloquer les autres lectures.
            computed = self._inner.embed(list(missing.values()))
            fresh = dict(zip(missing, computed, strict=True))
            found.update(fresh)
            with self._lock:
                self._vectors.update(fresh)
                while len(self._vectors) > self._capacity:
                    self._vectors.popitem(last=False)
        return [found[k] for k in keys]

    def dimension(self) -> int:
        return self._inner.dimension()
