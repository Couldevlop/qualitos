"""La demande de devis : listes blanches, bornes, champs exigés et conditionnels."""

from datetime import datetime, timezone

import pytest

from app.devis import domaine as d
from app.devis.domaine import DemandeDevis, DevisInvalide, TransitionInvalide, verifie_suivi
from tests.faux import DEVIS


def avec(**modifs):
    brut = dict(DEVIS)
    for cle, valeur in modifs.items():
        if valeur is ...:
            brut.pop(cle, None)
        else:
            brut[cle] = valeur
    return brut


def refuse(champ, **modifs):
    with pytest.raises(DevisInvalide) as refus:
        DemandeDevis.depuis(avec(**modifs))
    assert refus.value.champ == champ
    return refus.value


def test_une_demande_complete_est_acceptee():
    demande = DemandeDevis.depuis(DEVIS)
    assert demande.offre == "industrie"
    assert demande.contributeurs == 40
    assert demande.lecteurs == 300
    assert demande.certifications == ("iso9001", "iso14001")
    assert demande.soupcons == ()


@pytest.mark.parametrize("champ, table", [
    ("type_organisation", d.TYPES_ORGANISATION), ("secteur", d.SECTEURS),
    ("effectif", d.EFFECTIFS), ("sites", d.SITES), ("offre", d.OFFRES),
    ("deploiement", d.DEPLOIEMENTS), ("sso", d.SSO), ("demarrage", d.DEMARRAGES),
    ("certifie", d.OUI_NON), ("reprise", d.OUI_NON),
])
def test_chaque_liste_simple_accepte_ses_cles_et_refuse_le_reste(champ, table):
    for cle in table:
        modifs = {champ: cle}
        if champ == "certifie" and cle == "non":
            modifs["certifications"] = []
        DemandeDevis.depuis(avec(**modifs))
    refuse(champ, **{champ: "inconnue"})
    refuse(champ, **{champ: ["industrie"]})
    refuse(champ, **{champ: ...})


def test_le_budget_est_facultatif_mais_borne_a_sa_liste():
    for cle in d.BUDGETS:
        assert DemandeDevis.depuis(avec(budget=cle)).budget == cle
    assert DemandeDevis.depuis(avec(budget=...)).budget == ""
    refuse("budget", budget="illimite")


@pytest.mark.parametrize("champ, table", [
    ("certifications", d.NORMES), ("visees", d.NORMES),
    ("reprise_types", d.REPRISES), ("formations", d.FORMATIONS),
])
def test_chaque_liste_multiple_accepte_ses_cles_et_refuse_le_reste(champ, table):
    demande = DemandeDevis.depuis(avec(**{champ: list(reversed(list(table)))}))
    assert getattr(demande, champ) == tuple(table)  # remis dans l'ordre de la liste blanche
    refuse(champ, **{champ: ["inconnue"]})
    refuse(champ, **{champ: [1]})
    refuse(champ, **{champ: {"a": 1}})
    refuse(champ, **{champ: list(table) * 2 + ["x"]})


def test_une_valeur_unique_ou_repetee_est_lue_comme_une_liste():
    assert DemandeDevis.depuis(avec(formations="auditeurs")).formations == ("auditeurs",)
    assert DemandeDevis.depuis(avec(formations=["auditeurs", "auditeurs"])).formations == ("auditeurs",)
    assert DemandeDevis.depuis(avec(formations=None)).formations == ()


@pytest.mark.parametrize("champ", ["nom", "fonction", "courriel", "organisation", "pays"])
def test_les_champs_de_contact_sont_exiges(champ):
    assert refuse(champ, **{champ: "  "}).raison == "obligatoire"


def test_le_telephone_est_facultatif():
    assert DemandeDevis.depuis(avec(telephone=...)).telephone == ""


@pytest.mark.parametrize("champ, maximum", sorted(d.TEXTES.items()))
def test_chaque_texte_est_borne(champ, maximum):
    valeur = "a@b.fr" if champ == "courriel" else "x"
    trop = ("x" * (maximum - len(valeur) + 1) + valeur) if champ == "courriel" else "x" * (maximum + 1)
    refuse(champ, **{champ: trop})
    DemandeDevis.depuis(avec(**{champ: valeur}))


def test_un_texte_doit_etre_une_chaine():
    refuse("nom", nom=12)


def test_un_retour_a_la_ligne_est_refuse_dans_un_champ_d_une_ligne():
    refuse("nom", nom="Claire\nBcc: x@y.fr")


def test_un_retour_a_la_ligne_est_admis_dans_le_commentaire():
    assert DemandeDevis.depuis(avec(commentaire="ligne 1\nligne 2")).commentaire == "ligne 1\nligne 2"
    refuse("commentaire", commentaire="nul\x00")


def test_une_adresse_illisible_est_refusee():
    assert refuse("courriel", courriel="claire").raison == "adresse non reconnaissable"


@pytest.mark.parametrize("valeur, attendu", [("1", 1), (" 25 ", 25), (100000, 100000)])
def test_le_nombre_de_contributeurs_est_un_entier_borne(valeur, attendu):
    assert DemandeDevis.depuis(avec(contributeurs=valeur)).contributeurs == attendu


@pytest.mark.parametrize("valeur", ["0", "100001", "-3", "2,5", "beaucoup", True, 1.5])
def test_un_nombre_de_contributeurs_hors_bornes_est_refuse(valeur):
    refuse("contributeurs", contributeurs=valeur)


def test_les_contributeurs_sont_exiges_et_les_lecteurs_non():
    refuse("contributeurs", contributeurs="")
    assert DemandeDevis.depuis(avec(lecteurs="")).lecteurs is None
    refuse("lecteurs", lecteurs="1000001")


def test_certifiee_sans_certification_est_refusee():
    refuse("certifications", certifications=[], certifications_autre="")


def test_une_certification_libre_suffit():
    demande = DemandeDevis.depuis(avec(certifications=[], certifications_autre="ISO 55001"))
    assert demande.certifications_autre == "ISO 55001"


def test_sans_certification_les_champs_de_certification_sont_ignores():
    demande = DemandeDevis.depuis(avec(certifie="non", certifications=["inconnue"],
                                       certifications_autre="x", organisme="y"))
    assert demande.certifications == ()
    assert demande.certifications_autre == ""
    assert demande.organisme == ""


def test_une_certification_visee_exige_une_echeance():
    refuse("echeance", echeance="")
    refuse("echeance", visees=[], visees_autre="ISO 27001 l'an prochain", echeance="")


def test_sans_certification_visee_l_echeance_est_ignoree():
    assert DemandeDevis.depuis(avec(visees=[], echeance="inconnue")).echeance == ""


def test_une_reprise_exige_de_dire_quoi():
    refuse("reprise_types", reprise_types=[])


def test_sans_reprise_le_detail_est_ignore():
    demande = DemandeDevis.depuis(avec(reprise="non", reprise_types=["x"], reprise_volume="beaucoup"))
    assert demande.reprise_types == ()
    assert demande.reprise_volume == ""


@pytest.mark.parametrize("valeur", [False, "", "non", None, ...])
def test_sans_consentement_la_demande_est_refusee(valeur):
    refuse("consentement", consentement=valeur)


@pytest.mark.parametrize("valeur", [True, "oui", "on"])
def test_le_consentement_est_lu_sous_ses_formes_de_formulaire(valeur):
    assert DemandeDevis.depuis(avec(consentement=valeur)).consentement is True


def test_un_lien_dans_le_nom_est_refuse():
    refuse("nom", nom="Claire https://exemple.fr")


def test_du_balisage_est_refuse_ou_qu_il_soit():
    refuse("organisme", organisme="<script>alert(1)</script>")


def test_trop_de_liens_dans_le_commentaire_est_refuse_sous_le_nom_du_champ():
    refuse("commentaire", commentaire="a https://a.fr b https://b.fr c https://c.fr d")


def test_un_lien_dans_le_commentaire_est_signale():
    demande = DemandeDevis.depuis(avec(commentaire="Notre site : https://fonderie.fr, merci"))
    assert demande.soupcons
    assert demande.sujet().startswith("[à vérifier]")
    assert "N'ouvrez aucun lien" in demande.corps()


def test_le_sujet_nomme_l_organisation_et_l_offre():
    assert DemandeDevis.depuis(DEVIS).sujet() == (
        "Demande de devis QualitOS — Fonderie du Nord — Offre Industrie — industriels sous référentiel")


def test_le_courriel_regroupe_les_reponses_par_section_avec_leurs_intitules():
    corps = DemandeDevis.depuis(DEVIS).corps()
    for titre in ("CONTACT", "ORGANISATION", "CERTIFICATION", "OFFRE ET PÉRIMÈTRE",
                  "MISE EN ROUTE", "CALENDRIER", "COMMENTAIRES"):
        assert titre in corps
    assert "Certifications détenues : ISO 9001, ISO 14001" in corps
    assert "Effectif : 50 à 249 personnes" in corps
    assert "SSO ou annuaire LDAP : Je ne sais pas" in corps
    assert "iso9001" not in corps


def test_une_section_vide_n_apparait_pas_dans_le_courriel():
    corps = DemandeDevis.depuis(avec(commentaire="")).corps()
    assert "COMMENTAIRES" not in corps


def test_les_familles_de_modules_ne_sont_plus_demandees():
    # Décision des fondateurs : la question a été retirée. Une clé envoyée par
    # une page restée en cache est ignorée, ni stockée ni envoyée.
    demande = DemandeDevis.depuis(avec(modules=["pilotage"]))
    assert "modules" not in demande.en_dict()
    assert "modules" not in demande.corps().lower()
    assert not hasattr(d, "MODULES")


def test_la_forme_stockee_se_relit_a_l_identique():
    demande = DemandeDevis.depuis(DEVIS)
    assert DemandeDevis.relue(demande.en_dict()) == demande


def test_chaque_intitule_de_liste_est_unique():
    for table in (d.OFFRES, d.SECTEURS, d.NORMES, d.STATUTS, d.EFFECTIFS, d.SITES):
        assert len(set(table.values())) == len(table)


def test_le_suivi_n_accepte_que_les_statuts_connus_et_une_note_bornee():
    for statut in d.STATUTS:
        verifie_suivi(statut, "note")
    with pytest.raises(TransitionInvalide):
        verifie_suivi("perdu", "")
    with pytest.raises(TransitionInvalide):
        verifie_suivi("clos", "x" * (d.NOTE_MAX + 1))
    with pytest.raises(TransitionInvalide):
        verifie_suivi("clos", "nul\x00")


# --- l'issue du courriel d'alerte ---------------------------------------------

T = datetime(2026, 12, 19, 8, 30, tzinfo=timezone.utc)


def test_une_issue_par_defaut_est_inconnue():
    assert d.IssueAlerte() == d.IssueAlerte("inconnue", None, "")
    assert d.ALERTES[d.IssueAlerte().etat] == "Inconnue"


def test_une_raison_d_echec_est_bornee_et_tient_sur_une_ligne():
    issue = d.IssueAlerte.echec(T, "  a\r\nb\tc\x00" + "x" * 500)
    assert issue.etat == "echec" and issue.le == T
    assert issue.raison.startswith("a b c x")
    assert len(issue.raison) == d.RAISON_MAX
    assert d.IssueAlerte.echec(T, " \n ").raison == "raison non précisée"


def test_un_envoi_reussi_porte_sa_date():
    assert d.IssueAlerte.envoyee(T) == d.IssueAlerte("envoyee", T, "")


@pytest.mark.parametrize("etat, le, raison, attendu", [
    (None, None, None, d.IssueAlerte()),
    ("envoyee", None, None, d.IssueAlerte()),
    ("bizarre", T, "x", d.IssueAlerte()),
    ("envoyee", T, None, d.IssueAlerte("envoyee", T, "")),
    ("echec", T, "SMTPServerDisconnected", d.IssueAlerte("echec", T, "SMTPServerDisconnected")),
])
def test_une_issue_relue_n_invente_rien(etat, le, raison, attendu):
    assert d.IssueAlerte.relue(etat, le, raison) == attendu
