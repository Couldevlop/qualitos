"""Les erreurs partagées entre les couches, sans dépendance à un cadre."""


class DepotIndisponible(RuntimeError):
    """La base ne répond pas, ou a refusé l'opération."""
