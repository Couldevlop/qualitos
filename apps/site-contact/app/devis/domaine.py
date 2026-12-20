"""Le métier de la demande de devis : ce qu'elle contient et ce qui la rend recevable.

Aucune dépendance au web, au courriel ni à la base. Chaque liste de choix est une
LISTE BLANCHE : une valeur qui n'y figure pas est refusée, et le refus nomme le
champ. Les intitulés sont ceux de la page `devis.html` ; les clés sont celles que
le navigateur envoie. Une clé ajoutée d'un côté sans l'autre se voit aux tests.

Les listes reprennent ce que le site affiche déjà : offres (panneaux
`offres-<clé>`), secteurs (formulaire de démonstration), normes (section
« Normes ») et modes de déploiement (section « Sécurité »). Rien n'y est ajouté qui ne soit pas sur la page.
"""

from __future__ import annotations

import re
from dataclasses import dataclass, field
from datetime import datetime
from typing import Protocol

from ..soupcon import SaisieIrrecevable, examine

# --- listes blanches ---------------------------------------------------------

OFFRES = {
    "site": "Offre Site — PME certifiées",
    "industrie": "Offre Industrie — industriels sous référentiel",
    "groupe": "Offre Groupe — ETI multi-sites",
    "cabinet": "Console Cabinet — cabinets de conseil QSE",
    "petites": "Espace géré par votre cabinet — petites structures",
}

TYPES_ORGANISATION = {
    "pme": "PME",
    "eti": "ETI",
    "grand_groupe": "Grand groupe",
    "cabinet": "Cabinet de conseil ou de certification",
    "public": "Secteur public, collectivité",
    "sante": "Établissement de santé",
    "autre": "Association ou autre",
}

# Les secteurs du formulaire de démonstration, à l'identique.
SECTEURS = {
    "industrie": "Industrie",
    "automobile": "Automobile",
    "aeronautique": "Aéronautique et défense",
    "sante": "Santé et hôpital",
    "pharmacie": "Pharmacie et dispositifs médicaux",
    "agroalimentaire": "Agroalimentaire",
    "finance": "Banque, finance, assurance",
    "numerique": "Informatique et services numériques",
    "energie": "Énergie et réseaux",
    "construction": "Construction",
    "transport": "Transport et logistique",
    "public": "Secteur public",
    "formation": "Formation et enseignement",
    "autre": "Autre",
}

EFFECTIFS = {
    "1-9": "1 à 9 personnes",
    "10-49": "10 à 49 personnes",
    "50-249": "50 à 249 personnes",
    "250-999": "250 à 999 personnes",
    "1000-4999": "1 000 à 4 999 personnes",
    "5000+": "5 000 personnes et plus",
}

SITES = {
    "1": "1 site",
    "2": "2 sites",
    "3": "3 sites",
    "4-10": "4 à 10 sites",
    "10+": "Plus de 10 sites",
}

# Les normes citées par la section « Normes » du site, dans son ordre.
NORMES = {
    "iso9001": "ISO 9001", "iso14001": "ISO 14001", "iso45001": "ISO 45001",
    "iso27001": "ISO 27001", "iso22301": "ISO 22301", "iso50001": "ISO 50001",
    "iso37001": "ISO 37001", "iso31000": "ISO 31000", "iso19011": "ISO 19011",
    "iso10002": "ISO 10002",
    "iatf16949": "IATF 16949", "as9100": "AS9100 / EN 9100", "nadcap": "NADCAP",
    "vda63": "VDA 6.3", "apiq1": "API Q1", "iso17025": "ISO 17025",
    "iso13485": "ISO 13485", "iso14971": "ISO 14971", "iso15189": "ISO 15189",
    "mdr_ivdr": "Règlements MDR et IVDR", "fda": "FDA 21 CFR Part 11 et 820",
    "gamp5": "GAMP 5", "has": "HAS",
    "iso22000": "ISO 22000", "fssc22000": "FSSC 22000", "ifs": "IFS Food",
    "brcgs": "BRCGS", "globalgap": "GlobalG.A.P.", "haccp": "HACCP du Codex",
    "iso20000": "ISO 20000-1", "iso27017": "ISO 27017", "iso27018": "ISO 27018",
    "iso27701": "ISO 27701", "soc2": "SOC 2", "pcidss": "PCI DSS", "nis2": "NIS 2",
    "dora": "DORA", "rgpd": "RGPD", "aiact": "AI Act",
    "iso21001": "ISO 21001", "qualiopi": "Qualiopi", "iso18091": "ISO 18091",
    "rgaa": "RGAA 4.1 et WCAG 2.2",
}

ECHEANCES = {
    "moins6": "Moins de 6 mois",
    "6-12": "6 à 12 mois",
    "plus12": "Plus de 12 mois",
    "nondecide": "Pas encore décidé",
}

DEPLOIEMENTS = {
    "heberge": "Service hébergé",
    "infrastructure": "Sur votre infrastructure",
    "hybride": "Hybride",
}

REPRISES = {
    "documents": "Documents",
    "historique": "Historique (écarts, actions, indicateurs)",
    "audits": "Audits",
}

FORMATIONS = {
    "administrateurs": "Administrateurs",
    "utilisateurs_cles": "Utilisateurs clés",
    "auditeurs": "Auditeurs",
}

OUI_NON = {"oui": "Oui", "non": "Non"}
SSO = {"oui": "Oui", "non": "Non", "nsp": "Je ne sais pas"}

DEMARRAGES = {
    "immediat": "Dès que possible",
    "moins3": "Dans moins de 3 mois",
    "3-6": "Dans 3 à 6 mois",
    "plus6": "Dans plus de 6 mois",
    "nondecide": "Pas encore décidé",
}

BUDGETS = {
    "exercice_en_cours": "Budget de l'exercice en cours",
    "exercice_suivant": "Budget de l'exercice suivant",
    "non_defini": "Pas encore défini",
}

# Le cycle de traitement interne, vu depuis la page d'administration.
STATUTS = {
    "nouveau": "Nouveau",
    "en_cours": "En cours",
    "proforma": "Proforma envoyée",
    "clos": "Clos",
}

# --- bornes ------------------------------------------------------------------

TEXTES = {
    "nom": 120, "fonction": 120, "courriel": 254, "telephone": 40,
    "organisation": 160, "pays": 80, "pays_sites": 200,
    "certifications_autre": 200, "organisme": 120, "visees_autre": 200,
    "reprise_volume": 300, "outils": 1000, "commentaire": 4000,
}

CONTRIBUTEURS_MAX = 100_000
LECTEURS_MAX = 1_000_000

_ADRESSE = re.compile(r"^[^@\s]+@[^@\s.]+(\.[^@\s.]+)+$")
_INTERDITS_LIGNE = re.compile(r"[\r\n\x00-\x08\x0b\x0c\x0e-\x1f\x7f]")
_INTERDITS_TEXTE = re.compile(r"[\x00-\x08\x0b\x0c\x0e-\x1f\x7f]")
_TEXTES_LONGS = ("outils", "commentaire", "reprise_volume")


class DevisInvalide(ValueError):
    """La demande ne peut pas être reçue, et on sait dire quel champ reprendre."""

    def __init__(self, champ: str, raison: str) -> None:
        super().__init__(f"{champ} : {raison}")
        self.champ = champ
        self.raison = raison


def _texte(brut: dict[str, object], champ: str) -> str:
    valeur = brut.get(champ, "")
    if valeur is None:
        valeur = ""
    if not isinstance(valeur, str):
        raise DevisInvalide(champ, "texte attendu")
    texte = valeur.strip()
    interdits = _INTERDITS_TEXTE if champ in _TEXTES_LONGS else _INTERDITS_LIGNE
    if interdits.search(texte):
        raise DevisInvalide(champ, "caractères de contrôle interdits")
    if len(texte) > TEXTES[champ]:
        raise DevisInvalide(champ, f"au plus {TEXTES[champ]} caractères")
    return texte


def _choix(brut: dict[str, object], champ: str, liste: dict[str, str], requis: bool) -> str:
    valeur = brut.get(champ, "")
    if valeur in (None, ""):
        if requis:
            raise DevisInvalide(champ, "obligatoire")
        return ""
    if not isinstance(valeur, str) or valeur not in liste:
        raise DevisInvalide(champ, "valeur non reconnue")
    return valeur


def _choix_multiples(brut: dict[str, object], champ: str, liste: dict[str, str]) -> tuple[str, ...]:
    valeur = brut.get(champ, [])
    if valeur in (None, ""):
        return ()
    if isinstance(valeur, str):
        valeur = [valeur]
    if not isinstance(valeur, list) or len(valeur) > len(liste):
        raise DevisInvalide(champ, "liste non reconnue")
    retenues: list[str] = []
    for element in valeur:
        if not isinstance(element, str) or element not in liste:
            raise DevisInvalide(champ, "valeur non reconnue")
        if element not in retenues:
            retenues.append(element)
    # L'ordre de la liste blanche, pas celui de l'envoi : deux demandes qui
    # cochent la même chose se lisent pareil.
    return tuple(k for k in liste if k in retenues)


def _entier(brut: dict[str, object], champ: str, minimum: int, maximum: int, requis: bool) -> int | None:
    valeur = brut.get(champ, "")
    if valeur in (None, ""):
        if requis:
            raise DevisInvalide(champ, "obligatoire")
        return None
    if isinstance(valeur, bool):
        raise DevisInvalide(champ, "nombre entier attendu")
    if isinstance(valeur, int):
        nombre = valeur
    elif isinstance(valeur, str) and re.fullmatch(r"\d{1,7}", valeur.strip()):
        nombre = int(valeur.strip())
    else:
        raise DevisInvalide(champ, "nombre entier attendu")
    if not minimum <= nombre <= maximum:
        raise DevisInvalide(champ, f"entre {minimum} et {maximum}")
    return nombre


@dataclass(frozen=True)
class DemandeDevis:
    """Une demande de devis, déjà validée. Champs vides = non renseignés."""

    nom: str
    fonction: str
    courriel: str
    organisation: str
    pays: str
    type_organisation: str
    secteur: str
    effectif: str
    sites: str
    certifie: str
    offre: str
    contributeurs: int
    deploiement: str
    reprise: str
    sso: str
    demarrage: str
    consentement: bool
    telephone: str = ""
    pays_sites: str = ""
    certifications: tuple[str, ...] = ()
    certifications_autre: str = ""
    organisme: str = ""
    visees: tuple[str, ...] = ()
    visees_autre: str = ""
    echeance: str = ""
    lecteurs: int | None = None
    reprise_types: tuple[str, ...] = ()
    reprise_volume: str = ""
    formations: tuple[str, ...] = ()
    outils: str = ""
    budget: str = ""
    commentaire: str = ""
    soupcons: tuple[str, ...] = field(default=())

    @staticmethod
    def depuis(brut: dict[str, object]) -> "DemandeDevis":
        """Construit la demande à partir des champs reçus, ou refuse.

        Les champs conditionnels suivent la réponse qui les ouvre : sans
        certification déclarée, la liste des certifications est ignorée même si
        le navigateur l'envoie ; avec, elle devient exigée. Le serveur ne se fie
        pas à ce que la page a masqué.
        """
        t = {champ: _texte(brut, champ) for champ in TEXTES}

        for requis in ("nom", "fonction", "courriel", "organisation", "pays"):
            if not t[requis]:
                raise DevisInvalide(requis, "obligatoire")
        if not _ADRESSE.match(t["courriel"]):
            raise DevisInvalide("courriel", "adresse non reconnaissable")

        certifie = _choix(brut, "certifie", OUI_NON, True)
        certifications: tuple[str, ...] = ()
        if certifie == "oui":
            certifications = _choix_multiples(brut, "certifications", NORMES)
            if not certifications and not t["certifications_autre"]:
                raise DevisInvalide("certifications", "indiquez au moins une certification")
        else:
            t["certifications_autre"] = ""
            t["organisme"] = ""

        visees = _choix_multiples(brut, "visees", NORMES)
        echeance = ""
        if visees or t["visees_autre"]:
            echeance = _choix(brut, "echeance", ECHEANCES, True)

        reprise = _choix(brut, "reprise", OUI_NON, True)
        reprise_types: tuple[str, ...] = ()
        if reprise == "oui":
            reprise_types = _choix_multiples(brut, "reprise_types", REPRISES)
            if not reprise_types:
                raise DevisInvalide("reprise_types", "indiquez ce qui est à reprendre")
        else:
            t["reprise_volume"] = ""

        if brut.get("consentement") not in (True, "oui", "on"):
            raise DevisInvalide("consentement", "obligatoire pour que nous puissions vous répondre")

        valeurs_a_examiner = {
            "nom": t["nom"], "fonction": t["fonction"], "organisation": t["organisation"],
            "telephone": t["telephone"],
            "besoin": "\n".join(x for x in (t["commentaire"], t["outils"]) if x),
        }
        for champ in ("pays", "pays_sites", "certifications_autre", "organisme",
                      "visees_autre", "reprise_volume"):
            valeurs_a_examiner[champ] = t[champ]
        try:
            soupcons = examine(valeurs_a_examiner)
        except SaisieIrrecevable as refus:
            champ = "commentaire" if refus.champ == "besoin" else refus.champ
            raise DevisInvalide(champ, refus.raison) from None

        return DemandeDevis(
            nom=t["nom"], fonction=t["fonction"], courriel=t["courriel"],
            telephone=t["telephone"], organisation=t["organisation"], pays=t["pays"],
            type_organisation=_choix(brut, "type_organisation", TYPES_ORGANISATION, True),
            secteur=_choix(brut, "secteur", SECTEURS, True),
            effectif=_choix(brut, "effectif", EFFECTIFS, True),
            sites=_choix(brut, "sites", SITES, True),
            pays_sites=t["pays_sites"],
            certifie=certifie, certifications=certifications,
            certifications_autre=t["certifications_autre"], organisme=t["organisme"],
            visees=visees, visees_autre=t["visees_autre"], echeance=echeance,
            offre=_choix(brut, "offre", OFFRES, True),
            contributeurs=_entier(brut, "contributeurs", 1, CONTRIBUTEURS_MAX, True) or 1,
            lecteurs=_entier(brut, "lecteurs", 0, LECTEURS_MAX, False),
            deploiement=_choix(brut, "deploiement", DEPLOIEMENTS, True),
            reprise=reprise, reprise_types=reprise_types, reprise_volume=t["reprise_volume"],
            formations=_choix_multiples(brut, "formations", FORMATIONS),
            outils=t["outils"],
            sso=_choix(brut, "sso", SSO, True),
            demarrage=_choix(brut, "demarrage", DEMARRAGES, True),
            budget=_choix(brut, "budget", BUDGETS, False),
            commentaire=t["commentaire"],
            consentement=True,
            soupcons=soupcons,
        )

    # --- lecture -------------------------------------------------------------

    def sections(self) -> list[tuple[str, list[tuple[str, str]]]]:
        """Les réponses groupées comme sur la page, prêtes à lire.

        Sert au courriel, à la fiche de la page d'administration et à l'export :
        une seule mise en forme, donc un seul endroit où un champ peut manquer.
        """
        def liste(cles: tuple[str, ...], table: dict[str, str]) -> str:
            return ", ".join(table[c] for c in cles)

        def nombre(n: int | None) -> str:
            return "" if n is None else str(n)

        return [
            ("Contact", [
                ("Nom", self.nom), ("Fonction", self.fonction),
                ("Courriel", self.courriel), ("Téléphone", self.telephone),
                ("Organisation", self.organisation), ("Pays", self.pays),
            ]),
            ("Organisation", [
                ("Type d'organisation", TYPES_ORGANISATION[self.type_organisation]),
                ("Secteur", SECTEURS[self.secteur]),
                ("Effectif", EFFECTIFS[self.effectif]),
                ("Nombre de sites", SITES[self.sites]),
                ("Pays des sites", self.pays_sites),
            ]),
            ("Certification", [
                ("Déjà certifiée", OUI_NON[self.certifie]),
                ("Certifications détenues", liste(self.certifications, NORMES)),
                ("Autres certifications détenues", self.certifications_autre),
                ("Organisme certificateur", self.organisme),
                ("Certifications visées", liste(self.visees, NORMES)),
                ("Autres certifications visées", self.visees_autre),
                ("Échéance visée", ECHEANCES.get(self.echeance, "")),
            ]),
            ("Offre et périmètre", [
                ("Offre", OFFRES[self.offre]),
                ("Contributeurs", nombre(self.contributeurs)),
                ("Lecteurs (approximatif)", nombre(self.lecteurs)),
                ("Déploiement", DEPLOIEMENTS[self.deploiement]),
            ]),
            ("Mise en route", [
                ("Reprise de données", OUI_NON[self.reprise]),
                ("À reprendre", liste(self.reprise_types, REPRISES)),
                ("Volume approximatif", self.reprise_volume),
                ("Formation", liste(self.formations, FORMATIONS)),
                ("Outils à remplacer ou raccorder", self.outils),
                ("SSO ou annuaire LDAP", SSO[self.sso]),
            ]),
            ("Calendrier", [
                ("Démarrage souhaité", DEMARRAGES[self.demarrage]),
                ("Budget", BUDGETS.get(self.budget, "")),
            ]),
            ("Commentaires", [("Commentaires", self.commentaire)]),
        ]

    def sujet(self) -> str:
        sujet = f"Demande de devis QualitOS — {self.organisation} — {OFFRES[self.offre]}"
        return f"[à vérifier] {sujet}" if self.soupcons else sujet

    def corps(self) -> str:
        """Texte brut : il reprend la saisie d'un inconnu, rien n'y est interprété."""
        blocs: list[str] = []
        for titre, lignes in self.sections():
            remplies = [(i, v) for i, v in lignes if v]
            if not remplies:
                continue
            texte = "\n".join(f"{i} : {v}" for i, v in remplies)
            blocs.append(f"{titre.upper()}\n{texte}")
        alerte = ""
        if self.soupcons:
            motifs = "\n".join(f"- {m}" for m in self.soupcons)
            alerte = ("\n\n⚠ À vérifier avant de répondre :\n" + motifs
                      + "\nN'ouvrez aucun lien de ce message.")
        return ("\n\n".join(blocs) + alerte
                + "\n\n—\nDemande de devis reçue depuis qualitos.fr, consultable sur la page "
                  "d'administration du site.")

    def en_dict(self) -> dict[str, object]:
        """La forme stockée : des clés, jamais d'intitulés."""
        return {
            "nom": self.nom, "fonction": self.fonction, "courriel": self.courriel,
            "telephone": self.telephone, "organisation": self.organisation, "pays": self.pays,
            "type_organisation": self.type_organisation, "secteur": self.secteur,
            "effectif": self.effectif, "sites": self.sites, "pays_sites": self.pays_sites,
            "certifie": self.certifie, "certifications": list(self.certifications),
            "certifications_autre": self.certifications_autre, "organisme": self.organisme,
            "visees": list(self.visees), "visees_autre": self.visees_autre,
            "echeance": self.echeance, "offre": self.offre,
            "contributeurs": self.contributeurs, "lecteurs": self.lecteurs,
            "deploiement": self.deploiement,
            "reprise": self.reprise, "reprise_types": list(self.reprise_types),
            "reprise_volume": self.reprise_volume, "formations": list(self.formations),
            "outils": self.outils, "sso": self.sso, "demarrage": self.demarrage,
            "budget": self.budget, "commentaire": self.commentaire,
            "consentement": self.consentement, "soupcons": list(self.soupcons),
        }

    @staticmethod
    def relue(donnees: dict[str, object]) -> "DemandeDevis":
        """Reconstruit une demande stockée, sans la revalider (elle l'a été)."""
        d = dict(donnees)
        for cle in ("certifications", "visees", "reprise_types",
                    "formations", "soupcons"):
            d[cle] = tuple(d.get(cle) or ())  # type: ignore[arg-type]
        return DemandeDevis(**d)  # type: ignore[arg-type]


# --- le dossier, tel que l'équipe le traite ----------------------------------

class TransitionInvalide(ValueError):
    """Statut inconnu, ou note trop longue."""


NOTE_MAX = 4000


# L'issue du courriel d'alerte envoyé à l'équipe après l'enregistrement. Une
# demande enregistrée avant que l'issue ne soit notée — ou dont l'issue n'a pas
# pu l'être — reste « inconnue » : on n'en déduit rien.
ALERTES = {
    "envoyee": "Envoyée",
    "echec": "En échec",
    "inconnue": "Inconnue",
}

RAISON_MAX = 120


@dataclass(frozen=True)
class IssueAlerte:
    """Envoyée (avec la date), en échec (avec la date et une raison courte), ou inconnue."""

    etat: str = "inconnue"
    le: datetime | None = None
    raison: str = ""

    @staticmethod
    def envoyee(le: datetime) -> "IssueAlerte":
        return IssueAlerte("envoyee", le)

    @staticmethod
    def echec(le: datetime, raison: str) -> "IssueAlerte":
        # Bornée et sur une ligne : la raison s'affiche telle quelle dans la liste.
        propre = " ".join("".join(c if c.isprintable() else " " for c in raison).split())
        return IssueAlerte("echec", le, propre[:RAISON_MAX] or "raison non précisée")

    @staticmethod
    def relue(etat: str | None, le: datetime | None, raison: str | None) -> "IssueAlerte":
        """Relit une issue stockée ; une valeur absente ou inconnue reste « inconnue »."""
        if etat not in ("envoyee", "echec") or le is None:
            return IssueAlerte()
        return IssueAlerte(etat, le, raison or "")


@dataclass(frozen=True)
class Dossier:
    """Une demande reçue et son suivi interne."""

    identifiant: str
    recue_le: datetime
    statut: str
    note: str
    demande: DemandeDevis
    alerte: IssueAlerte = IssueAlerte()


@dataclass(frozen=True)
class Filtre:
    statut: str = ""
    offre: str = ""
    du: datetime | None = None
    au: datetime | None = None


def verifie_suivi(statut: str, note: str) -> None:
    """L'invariant du suivi : un statut de la liste, une note bornée."""
    if statut not in STATUTS:
        raise TransitionInvalide("statut non reconnu")
    if len(note) > NOTE_MAX or _INTERDITS_TEXTE.search(note):
        raise TransitionInvalide("note refusée")


class DepotDevis(Protocol):
    """Port de persistance, réalisé par l'infrastructure."""

    def enregistre(self, demande: DemandeDevis, recue_le: datetime) -> str: ...

    def liste(self, filtre: Filtre, limite: int) -> list[Dossier]: ...

    def lis(self, identifiant: str) -> Dossier | None: ...

    def suit(self, identifiant: str, statut: str, note: str, le: datetime) -> bool: ...

    def note_alerte(self, identifiant: str, issue: IssueAlerte) -> None: ...

    def purge(self, avant: datetime) -> int: ...
