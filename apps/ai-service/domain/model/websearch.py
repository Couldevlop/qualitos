"""Recherche web à sens unique pour la rédaction de procédures (ADR 0167).

Le domaine porte les LISTES FERMÉES de la fenêtre « Nouvelle procédure » et la
seule façon d'en tirer une requête. Une requête web ne se construit qu'à partir
de ces libellés : jamais de l'organisation, du contexte, d'un texte de la GED ni
d'une sortie de modèle. Un code inconnu est refusé, il n'est pas « nettoyé » : un
texte libre glissé dans un champ de code ne doit jamais atteindre un moteur de
recherche.
"""
from __future__ import annotations

from dataclasses import dataclass

from domain.model.errors import DomainError

# Catégories : préfixe de code -> (libellé, sous-catégories dans l'ordre de la maquette).
# Le code d'une sous-catégorie est « <PRÉFIXE>-<rang> » (rang à partir de 1), plus
# « <PRÉFIXE>-AUTRE » pour « Autre (à préciser dans le contexte) ».
CATEGORIES: dict[str, tuple[str, tuple[str, ...]]] = {
    "PRO": ("Production", (
        "Planification et ordonnancement",
        "Fabrication et assemblage",
        "Contrôle en cours de production",
        "Conditionnement et expédition",
        "Lancement de série (APQP/PPAP)",
    )),
    "QUA": ("Qualité", (
        "Maîtrise des non-conformités",
        "Actions correctives et préventives",
        "Audits internes",
        "Maîtrise documentaire",
        "Étalonnage et métrologie",
        "Traitement des réclamations clients",
        "Contrôle à réception",
    )),
    "ACH": ("Achats et fournisseurs", (
        "Sélection et qualification des fournisseurs",
        "Évaluation périodique des fournisseurs",
        "Gestion des écarts fournisseurs",
    )),
    "MAI": ("Maintenance", (
        "Maintenance préventive",
        "Maintenance corrective",
        "Gestion du parc d’équipements",
    )),
    "LOG": ("Logistique", (
        "Réception et stockage",
        "Gestion des stocks",
        "Expédition et transport",
        "Traçabilité des lots",
    )),
    "RHU": ("Ressources humaines", (
        "Recrutement et intégration",
        "Compétences et formation",
        "Habilitations",
    )),
    "SSE": ("Santé, sécurité, environnement", (
        "Évaluation des risques",
        "Gestion des déchets",
        "Incidents et accidents",
        "Conformité réglementaire",
    )),
    "RED": ("Recherche et développement", (
        "Conception et développement",
        "Gestion des changements",
        "Validation et essais",
    )),
    "COM": ("Commercial et relation client", (
        "Revue de contrat",
        "Mesure de la satisfaction client",
        "Gestion des offres",
    )),
    "DIR": ("Direction et pilotage", (
        "Revue de direction",
        "Risques et opportunités",
        "Objectifs et indicateurs",
    )),
}

AUTRE_SUFFIX = "AUTRE"

SECTEURS: dict[str, str] = {
    "TOUS": "Tous secteurs",
    "AERO_DEFENSE": "Aéronautique et défense",
    "AUTOMOBILE": "Automobile",
    "SANTE_DM": "Santé et dispositifs médicaux",
    "AGRO": "Agroalimentaire",
    "INDUSTRIE": "Industrie manufacturière",
    "SERVICES_PUBLIC": "Services, formation et secteur public",
}
# « Tous secteurs » ne précise rien : il n'entre pas dans la requête.
SECTEUR_NEUTRE = "TOUS"

REFERENTIELS: dict[str, str] = {
    "ISO_9001": "ISO 9001",
    "ISO_14001": "ISO 14001",
    "ISO_45001": "ISO 45001",
    "IATF_16949": "IATF 16949",
    "AS9100": "AS9100 / EN 9100",
    "ISO_13485": "ISO 13485",
    "ISO_22000": "ISO 22000 / FSSC 22000",
    "IFS_FOOD": "IFS Food",
    "QUALIOPI": "Qualiopi",
    "ISO_27001": "ISO 27001",
}

TYPES: dict[str, str] = {
    "PILOTAGE": "Pilotage",
    "REALISATION": "Réalisation",
    "SUPPORT": "Support",
}

MAX_RESULTS = 8


class InvalidSearchCriteriaError(DomainError):
    """Un critère n'appartient pas aux listes fermées."""

    code = "invalid-search-criteria"
    http_status = 422


class WebSearchUnavailableError(DomainError):
    """Le moteur de recherche n'est pas configuré ou n'a pas répondu."""

    code = "web-search-unavailable"
    http_status = 503


def sous_categorie_label(categorie: str, sous_categorie: str) -> str | None:
    """Libellé d'une sous-catégorie, ``None`` pour « Autre ».

    :raises InvalidSearchCriteriaError: code inconnu ou étranger à la catégorie.
    """
    if categorie not in CATEGORIES:
        raise InvalidSearchCriteriaError("catégorie inconnue")
    prefix, _, rank = sous_categorie.partition("-")
    if prefix != categorie or not rank:
        raise InvalidSearchCriteriaError("sous-catégorie étrangère à la catégorie")
    if rank == AUTRE_SUFFIX:
        return None
    subs = CATEGORIES[categorie][1]
    if not rank.isascii() or not rank.isdigit() or rank != str(int(rank)) \
            or not 1 <= int(rank) <= len(subs):
        raise InvalidSearchCriteriaError("sous-catégorie inconnue")
    return subs[int(rank) - 1]


@dataclass(frozen=True)
class ProcedureSearchCriteria:
    """Critères fermés d'une recherche ; la construction valide chaque code."""

    categorie: str
    sous_categorie: str
    secteur: str
    type: str
    referentiels: tuple[str, ...]

    def __post_init__(self) -> None:
        sous_categorie_label(self.categorie, self.sous_categorie)
        if self.secteur not in SECTEURS:
            raise InvalidSearchCriteriaError("secteur inconnu")
        if self.type not in TYPES:
            raise InvalidSearchCriteriaError("type inconnu")
        for ref in self.referentiels:
            if ref not in REFERENTIELS:
                raise InvalidSearchCriteriaError("référentiel inconnu")
        # Dédoublonnage dans l'ordre de saisie : la requête reste déterministe.
        object.__setattr__(self, "referentiels", tuple(dict.fromkeys(self.referentiels)))

    def query(self) -> str:
        """Requête construite UNIQUEMENT à partir des libellés des listes fermées.

        Le type (pilotage, réalisation, support) est validé mais n'entre pas dans
        la requête : ce mot isolé n'apporte rien à un moteur généraliste et
        dilue les résultats. « Autre » et « Tous secteurs » n'y entrent pas non
        plus, puisqu'ils ne précisent rien.
        """
        parts = ["procédure"]
        sub = sous_categorie_label(self.categorie, self.sous_categorie)
        if sub is not None:
            parts.append(sub)
        parts.append(CATEGORIES[self.categorie][0])
        parts.extend(REFERENTIELS[r] for r in self.referentiels)
        if self.secteur != SECTEUR_NEUTRE:
            parts.append(SECTEURS[self.secteur])
        return " ".join(parts)

    def short_query(self) -> str | None:
        """Requête courte : le libellé du premier référentiel choisi, ou ``None``.

        Mesuré en préprod sur SearXNG : la requête longue « procédure Maîtrise
        documentaire Qualité ISO 9001 » ne rend rien, « ISO 9001 » seul rend l'article
        de Wikipédia ; deux référentiels joints (« ISO 9001 ISO 14001 ») ne rendent
        rien non plus. Elle ne porte donc qu'un référentiel, pris dans la liste
        fermée, dans l'ordre de saisie. D'un libellé double, seule la première
        désignation est gardée : « AS9100 / EN 9100 » a fait répondre le moteur
        Wikipédia en erreur HTTP à deux reprises, et SearXNG suspend alors ce moteur
        pour les recherches suivantes ; « AS9100 » et « ISO 22000 » ne l'ont pas fait.
        Sans référentiel, pas de requête courte.
        """
        if not self.referentiels:
            return None
        return REFERENTIELS[self.referentiels[0]].split(" / ", 1)[0]


@dataclass(frozen=True)
class RawWebResult:
    """Résultat brut d'un moteur : champs non fiables, à assainir avant tout usage."""

    title: object
    url: object
    snippet: object


@dataclass(frozen=True)
class WebResult:
    """Résultat assaini : titre, adresse http(s) et extrait, rien d'autre."""

    title: str
    url: str
    snippet: str
