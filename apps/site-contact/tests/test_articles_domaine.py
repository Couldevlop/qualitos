"""Les articles : états, transitions, complétude, figeage de l'adresse et de la date."""

from dataclasses import replace
from datetime import datetime, timedelta, timezone

import pytest

from app.articles.domaine import (
    AUTEURS, Article, ArticleInvalide, Contenu, Etat, adresse_depuis, affiche_paris,
    instant_paris, jour_paris, saisie_paris,
)

UTC = timezone.utc
T0 = datetime(2027, 1, 12, 7, 30, tzinfo=UTC)  # 08:30 à Paris


def contenu(**modifs):
    base = dict(
        titre="Cinq étapes pour un audit", adresse="cinq-etapes", resume="Un résumé.",
        auteur="Waopron COULIBALY", texte="Du texte.", alt="", video="",
    )
    base.update(modifs)
    return Contenu(**base)


def brouillon(**modifs):
    return Article("a1", contenu(**modifs), None, False, 1, None, None)


def programme(quand=T0, **modifs):
    return replace(brouillon(**modifs), publie_le=quand)


def refuse(operation):
    with pytest.raises(ArticleInvalide) as refus:
        operation()
    return refus.value


def test_les_auteurs_sont_exactement_ceux_de_la_maison():
    assert AUTEURS == ("Dr. Ahmed EL MOUATASSIM", "Waopron COULIBALY")


# --- états -------------------------------------------------------------------

def test_les_quatre_etats():
    assert brouillon().etat(T0) is Etat.BROUILLON
    assert programme().etat(T0 - timedelta(seconds=1)) is Etat.PROGRAMME
    assert programme().etat(T0) is Etat.PUBLIE
    assert replace(programme(), retire=True).etat(T0 + timedelta(days=1)) is Etat.RETIRE


def test_programme_a_0830_paris_bascule_a_la_seconde():
    quand = instant_paris("2027-01-12T08:30")
    assert programme(quand).etat(datetime(2027, 1, 12, 7, 29, 59, tzinfo=UTC)) is Etat.PROGRAMME
    assert programme(quand).etat(datetime(2027, 1, 12, 7, 30, 0, tzinfo=UTC)) is Etat.PUBLIE


# --- modification ------------------------------------------------------------

def test_un_brouillon_incomplet_est_accepte():
    vide = Contenu("", "", "", "", "", "", "")
    assert brouillon().modifie(vide, T0).contenu == vide


def test_modifie_ne_touche_pas_a_la_version():
    assert brouillon().modifie(contenu(titre="Autre"), T0).version == 1


def test_les_bornes_et_le_format_valent_aussi_pour_un_brouillon():
    for champ, trop_long in [
        ("titre", "t" * 121), ("adresse", "a" * 81), ("resume", "r" * 201),
        ("texte", "x" * 30_001), ("alt", "a" * 201), ("video", "https://youtu.be/" + "a" * 500),
    ]:
        erreur = refuse(lambda: brouillon().modifie(contenu(**{champ: trop_long}), T0))
        assert champ in erreur.erreurs
    assert brouillon().modifie(contenu(titre="t" * 120, texte="x" * 30_000), T0)


@pytest.mark.parametrize("adresse", ["Majuscule", "avec espace", "-debut", "fin-", "double--tiret", "é"])
def test_adresse_mal_formee(adresse):
    assert "adresse" in refuse(lambda: brouillon().modifie(contenu(adresse=adresse), T0)).erreurs


def test_auteur_inconnu_refuse_vide_tolere_en_brouillon():
    assert "auteur" in refuse(lambda: brouillon().modifie(contenu(auteur="Quelqu'un"), T0)).erreurs
    assert brouillon().modifie(contenu(auteur=""), T0)


@pytest.mark.parametrize("lien", [
    "https://www.linkedin.com/posts/x", "https://linkedin.com/x", "https://fr-fr.facebook.com/v",
    "https://instagram.com/p/1", "https://www.tiktok.com/@a/video/1", "https://youtu.be/abc",
    "https://www.youtube.com/watch?v=abc",
])
def test_videos_admises(lien):
    assert brouillon().modifie(contenu(video=lien), T0)


@pytest.mark.parametrize("lien", [
    "http://youtube.com/x", "https://evilyoutube.com/x", "https://youtube.com.evil.fr/x",
    "https://youtube.com@evil.fr/x", "https://evil.fr/youtube.com", "javascript:alert(1)",
    "//youtube.com/x", "https://youtube.com/a b", "https://youtube.com:8443/x", "youtube.com", "https://youtube.com:port/x",
    "https://evil.fr\\.youtube.com/x", "https://evil.fr\t.youtube.com/x", "https://youtube.com@evil.fr/",
    "https://evil.fr#.youtube.com", "https://evilyoutube.com/", "https://evil.fr?.youtube.com",
])
def test_videos_refusees(lien):
    assert "video" in refuse(lambda: brouillon().modifie(contenu(video=lien), T0)).erreurs


def test_publier_exige_tous_les_champs_un_message_par_champ():
    vide = Contenu("", "", "", "", "", "", "")
    erreur = refuse(lambda: brouillon().modifie(vide, T0).publie(T0, T0))
    assert set(erreur.erreurs) == {"titre", "adresse", "resume", "auteur", "texte"}
    assert all(message for message in erreur.erreurs.values())


def test_le_texte_blanc_compte_comme_vide_a_la_publication():
    assert "texte" in refuse(lambda: brouillon(texte="  \n ").publie(T0, T0)).erreurs


def test_alt_obligatoire_si_une_image_existe():
    avec_image = replace(brouillon(), image="f1")
    assert "alt" in refuse(lambda: avec_image.publie(T0, T0)).erreurs
    assert replace(avec_image, contenu=contenu(alt="Un schéma")).publie(T0, T0)


def test_publier_maintenant_et_date_passee():
    assert brouillon().publie(T0, T0).etat(T0) is Etat.PUBLIE
    assert brouillon().publie(T0 + timedelta(hours=1), T0).etat(T0) is Etat.PROGRAMME
    assert "publie_le" in refuse(lambda: brouillon().publie(T0 - timedelta(seconds=1), T0)).erreurs


def test_publier_refuse_un_article_deja_sorti_ou_retire():
    for article in (programme(T0 - timedelta(days=1)), replace(programme(), retire=True)):
        assert "etat" in refuse(lambda: article.publie(T0 + timedelta(days=2), T0)).erreurs


def test_un_article_programme_change_de_date_ou_sort_tout_de_suite():
    futur = programme(T0 + timedelta(days=1))
    plus_tard = futur.publie(T0 + timedelta(days=3), T0)
    assert plus_tard.publie_le == T0 + timedelta(days=3) and plus_tard.etat(T0) is Etat.PROGRAMME
    assert futur.publie(T0, T0).etat(T0) is Etat.PUBLIE
    assert "publie_le" in refuse(lambda: futur.publie(T0 - timedelta(seconds=1), T0)).erreurs
    incomplet = replace(futur, contenu=contenu(resume=""))
    assert "resume" in refuse(lambda: incomplet.publie(T0, T0)).erreurs


def test_un_article_programme_ou_publie_reste_complet():
    for article in (programme(T0 + timedelta(days=1)), programme(T0 - timedelta(days=1))):
        erreur = refuse(lambda: article.modifie(contenu(resume=""), T0))
        assert "resume" in erreur.erreurs


def test_adresse_figee_des_la_sortie_meme_retire():
    sorti = programme(T0 - timedelta(days=1))
    assert "adresse" in refuse(lambda: sorti.modifie(contenu(adresse="autre"), T0)).erreurs
    retire = replace(sorti, retire=True)
    assert "adresse" in refuse(lambda: retire.modifie(contenu(adresse="autre"), T0)).erreurs
    assert sorti.modifie(contenu(titre="Nouveau titre"), T0).contenu.titre == "Nouveau titre"


def test_adresse_libre_tant_que_programme():
    futur = programme(T0 + timedelta(days=1))
    assert futur.modifie(contenu(adresse="autre"), T0).contenu.adresse == "autre"


def test_un_retire_peut_devenir_incomplet_mais_pas_etre_republie_ainsi():
    retire = replace(programme(T0 - timedelta(days=1)), retire=True)
    incomplet = retire.modifie(contenu(resume=""), T0)
    assert "resume" in refuse(lambda: incomplet.republie(T0)).erreurs


# --- transitions -------------------------------------------------------------

def test_deprogramme():
    futur = programme(T0 + timedelta(days=1)).deprogramme(T0)
    assert futur.publie_le is None and futur.etat(T0) is Etat.BROUILLON
    for article in (brouillon(), programme(), replace(programme(), retire=True)):
        assert "etat" in refuse(lambda: article.deprogramme(T0)).erreurs


def test_retire_du_site():
    assert programme().retire_du_site(T0).etat(T0) is Etat.RETIRE
    for article in (brouillon(), programme(T0 + timedelta(days=1)), replace(programme(), retire=True)):
        assert "etat" in refuse(lambda: article.retire_du_site(T0)).erreurs


def test_republie_garde_sa_date():
    retire = programme().retire_du_site(T0)
    rendu = retire.republie(T0 + timedelta(days=3))
    assert rendu.publie_le == T0 and rendu.etat(T0 + timedelta(days=3)) is Etat.PUBLIE
    for article in (brouillon(), programme(T0 + timedelta(days=1)), programme()):
        assert "etat" in refuse(lambda: article.republie(T0)).erreurs


def test_message_de_transition_en_francais_clair():
    erreur = refuse(lambda: brouillon().retire_du_site(T0))
    assert "publié" in str(erreur)


def test_supprimable_seulement_si_jamais_sorti():
    assert brouillon().supprimable(T0)
    assert programme(T0 + timedelta(seconds=1)).supprimable(T0)
    assert not programme().supprimable(T0)
    assert not replace(programme(), retire=True).supprimable(T0)


# --- adresse et heure --------------------------------------------------------

def test_adresse_depuis():
    assert adresse_depuis("L’audit : 5 étapes, déjà ?") == "l-audit-5-etapes-deja"
    assert adresse_depuis("Œuvre — très ÉLÉGANTE") == "oeuvre-tres-elegante"
    assert adresse_depuis("日本語 !!") == ""
    assert adresse_depuis("") == ""


def test_adresse_coupee_a_80_sans_tiret_final():
    titre = "a" * 79 + " bbb"
    assert adresse_depuis(titre) == "a" * 79
    long = adresse_depuis("mot " * 40)
    assert len(long) <= 80 and not long.endswith("-")


def test_adresse_generee_est_toujours_valide():
    adresse = adresse_depuis("Qualité & Sécurité — 2027 !")
    assert brouillon().modifie(contenu(adresse=adresse), T0)


@pytest.mark.parametrize("saisie, attendu", [
    ("2027-01-12T08:30", datetime(2027, 1, 12, 7, 30, tzinfo=UTC)),
    ("2027-07-13T08:30", datetime(2027, 7, 13, 6, 30, tzinfo=UTC)),
    ("2027-10-31T02:30", datetime(2027, 10, 31, 0, 30, tzinfo=UTC)),
])
def test_instant_paris(saisie, attendu):
    instant = instant_paris(saisie)
    assert instant == attendu and instant.utcoffset() == timedelta(0)


@pytest.mark.parametrize("saisie", ["2027-03-28T02:30", "n'importe quoi", "", "2027-13-01T08:30", "2027-01-12 08:30"])
def test_instant_paris_refuse(saisie):
    assert "publie_le" in refuse(lambda: instant_paris(saisie)).erreurs


def test_affichage_et_saisie_paris():
    assert saisie_paris(T0) == "2027-01-12T08:30"
    assert affiche_paris(T0) == "12 janvier 2027 à 08:30"
    # Le jour est celui de Paris, pas celui d'UTC, et le premier du mois s'écrit « 1er ».
    assert jour_paris(datetime(2027, 2, 28, 23, 30, tzinfo=UTC)) == "1er mars 2027"
    ete = datetime(2027, 7, 13, 6, 30, tzinfo=UTC)
    assert saisie_paris(ete) == "2027-07-13T08:30"
    assert instant_paris(saisie_paris(ete)) == ete


def test_instant_paris_refuse_une_date_hors_des_bornes_representables():
    assert "publie_le" in refuse(lambda: instant_paris("0001-01-01T00:00")).erreurs
