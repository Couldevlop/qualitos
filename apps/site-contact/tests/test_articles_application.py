"""Le service des articles, contre un dépôt en mémoire : la règle, pas le SQL."""

from datetime import datetime, timedelta, timezone

import pytest

from app.articles.application import ServiceArticles
from app.articles.assainissement import assainis
from app.articles.domaine import (
    PAR_PAGE, AdresseDejaPrise, ArticleIntrouvable, ArticleInvalide, ConflitDeVersion, Contenu, Etat,
    PlaceEpuisee,
)
from app.articles.fichiers import MORCEAU, FichierRefuse
from app.erreurs import DepotIndisponible
from tests.faux import DepotArticlesMemoire, HorlogeUtc

T0 = datetime(2027, 1, 12, 7, 30, tzinfo=timezone.utc)
PNG = b"\x89PNG\r\n\x1a\n" + b"x" * 100
PDF = b"%PDF-1.7\n" + b"y" * 100


def contenu(**modifs):
    base = dict(titre="Cinq étapes pour un audit", adresse="cinq-etapes", resume="Un résumé.",
                auteur="Waopron COULIBALY", texte="Du texte.", alt="", video="")
    base.update(modifs)
    return Contenu(**base)


@pytest.fixture
def horloge():
    return HorlogeUtc(T0)


@pytest.fixture
def depot():
    return DepotArticlesMemoire()


@pytest.fixture
def service(depot, horloge):
    return ServiceArticles(depot, horloge, assainis)


def sorti(service, **modifs):
    a = service.cree(contenu(**modifs))
    return service.programme(a.identifiant, a.version, service._horloge())


def test_un_article_cree_est_un_brouillon_a_la_version_1(service, horloge):
    a = service.cree(contenu())
    assert a.version == 1 and a.etat(horloge()) is Etat.BROUILLON
    assert service.lis(a.identifiant) == a
    assert service.liste() == [a]


def test_un_brouillon_vide_est_accepte_mais_pas_un_format_invalide(service):
    assert service.cree(contenu(titre="", adresse="", resume="", auteur="", texte=""))
    with pytest.raises(ArticleInvalide) as e:
        service.cree(contenu(adresse="Pas Valide"))
    assert "adresse" in e.value.erreurs


def test_lis_un_inconnu_rend_none(service):
    assert service.lis("inconnu") is None


def test_deux_modifications_de_la_meme_version_la_seconde_est_refusee(service):
    a = service.cree(contenu())
    service.modifie(a.identifiant, a.version, contenu(titre="Premier"))
    with pytest.raises(ConflitDeVersion):
        service.modifie(a.identifiant, a.version, contenu(titre="Second"))
    assert service.lis(a.identifiant).contenu.titre == "Premier"


def test_modifier_un_inconnu(service):
    with pytest.raises(ArticleIntrouvable):
        service.modifie("inconnu", 1, contenu())


def test_modifier_applique_la_regle_du_domaine(service):
    a = sorti(service)
    with pytest.raises(ArticleInvalide) as e:
        service.modifie(a.identifiant, a.version, contenu(adresse="autre"))
    assert "adresse" in e.value.erreurs


def test_adresse_deja_prise_a_la_creation_et_a_la_modification(service):
    service.cree(contenu())
    with pytest.raises(AdresseDejaPrise):
        service.cree(contenu())
    b = service.cree(contenu(adresse="autre"))
    with pytest.raises(AdresseDejaPrise):
        service.modifie(b.identifiant, b.version, contenu())


def test_publier_maintenant_ou_programmer(service, horloge):
    a = service.cree(contenu())
    publie = service.programme(a.identifiant, a.version, service._horloge())
    assert publie.publie_le == T0 and publie.etat(horloge()) is Etat.PUBLIE and publie.version == 2
    b = service.cree(contenu(adresse="b"))
    prog = service.programme(b.identifiant, b.version, T0 + timedelta(days=1))
    assert prog.etat(horloge()) is Etat.PROGRAMME


def test_un_programme_change_de_date(service):
    a = service.cree(contenu())
    p = service.programme(a.identifiant, a.version, T0 + timedelta(days=1))
    q = service.programme(p.identifiant, p.version, T0 + timedelta(days=2))
    assert q.publie_le == T0 + timedelta(days=2)


def test_deprogramme_retire_republie(service, horloge):
    a = service.cree(contenu())
    p = service.programme(a.identifiant, a.version, T0 + timedelta(days=1))
    assert service.deprogramme(p.identifiant, p.version).etat(horloge()) is Etat.BROUILLON
    s = sorti(service, adresse="b")
    r = service.retire(s.identifiant, s.version)
    assert r.etat(horloge()) is Etat.RETIRE
    assert service.republie(r.identifiant, r.version).etat(horloge()) is Etat.PUBLIE


def test_une_transition_refusee_laisse_l_article_intact(service):
    a = service.cree(contenu())
    with pytest.raises(ArticleInvalide):
        service.retire(a.identifiant, a.version)
    assert service.lis(a.identifiant) == a


def test_une_transition_sur_une_version_perimee(service):
    a = service.cree(contenu())
    service.programme(a.identifiant, a.version, service._horloge())
    with pytest.raises(ConflitDeVersion):
        service.programme(a.identifiant, a.version, service._horloge())


def test_transitions_sur_un_inconnu(service):
    for appel in (lambda: service.programme("x", 1, service._horloge()), lambda: service.deprogramme("x", 1),
                  lambda: service.retire("x", 1), lambda: service.republie("x", 1),
                  lambda: service.supprime("x", 1), lambda: service.depose("x", "pdf", PDF),
                  lambda: service.enleve("x", "pdf")):
        with pytest.raises(ArticleIntrouvable):
            appel()


def test_un_programme_devient_visible_quand_l_horloge_avance(service, horloge):
    a = service.cree(contenu())
    service.programme(a.identifiant, a.version, T0 + timedelta(hours=1))
    assert service.public("cinq-etapes") is None
    assert service.tous_publics() == []
    horloge.avance(hours=1)
    assert service.public("cinq-etapes").identifiant == a.identifiant
    assert [x.identifiant for x in service.tous_publics()] == [a.identifiant]


def test_un_retire_n_est_plus_public(service):
    a = sorti(service)
    service.retire(a.identifiant, a.version)
    assert service.public("cinq-etapes") is None


def test_supprimer_seulement_un_article_jamais_sorti(service):
    brouillon = service.cree(contenu(adresse="a"))
    service.supprime(brouillon.identifiant, brouillon.version)
    assert service.lis(brouillon.identifiant) is None
    p = service.cree(contenu(adresse="b"))
    p = service.programme(p.identifiant, p.version, T0 + timedelta(days=1))
    service.supprime(p.identifiant, p.version)
    s = sorti(service, adresse="c")
    with pytest.raises(ArticleInvalide):
        service.supprime(s.identifiant, s.version)
    assert service.lis(s.identifiant) is not None


def test_supprimer_sur_une_version_perimee(service):
    a = service.cree(contenu())
    with pytest.raises(ConflitDeVersion):
        service.supprime(a.identifiant, a.version + 1)


def test_pagination_12_par_page(service, horloge):
    assert service.publics(1) == ([], 1)
    for i in range(PAR_PAGE + 1):
        sorti(service, adresse=f"a{i}")
        horloge.avance(minutes=1)
    page1, pages = service.publics(1)
    page2, _ = service.publics(2)
    assert pages == 2 and len(page1) == PAR_PAGE and len(page2) == 1
    assert service.publics(3) == ([], 2) and service.publics(0) == ([], 2)
    assert page1[0].contenu.adresse == f"a{PAR_PAGE}"  # le plus récemment publié d'abord


# --- fichiers ----------------------------------------------------------------

def test_deposer_un_pdf_et_le_relire_par_l_admin(service):
    a = service.cree(contenu())
    b = service.depose(a.identifiant, "pdf", PDF)
    assert b.version == a.version + 1 and b.pdf
    f = service.fichier_admin(a.identifiant, "pdf")
    assert (f.type_mime, f.taille, f.nom, f.identifiant) == (
        "application/pdf", len(PDF), "cinq-etapes.pdf", b.pdf)
    assert b"".join(f.morceaux()) == PDF


def test_le_nom_d_un_brouillon_sans_adresse(service):
    a = service.cree(contenu(adresse=""))
    service.depose(a.identifiant, "image", PNG)
    assert service.fichier_admin(a.identifiant, "image").nom == "article.png"


def test_deposer_valide_le_type_et_la_taille(service):
    a = service.cree(contenu())
    with pytest.raises(FichierRefuse):
        service.depose(a.identifiant, "pdf", PNG)
    with pytest.raises(FichierRefuse):
        service.depose(a.identifiant, "image", b"")
    with pytest.raises(ValueError):
        service.depose(a.identifiant, "gif", PNG)
    assert service.lis(a.identifiant).version == a.version


def test_remplacer_un_fichier_donne_un_nouvel_identifiant(service):
    a = service.cree(contenu())
    premier = service.depose(a.identifiant, "pdf", PDF)
    second = service.depose(a.identifiant, "pdf", PDF + b"z")
    assert second.pdf != premier.pdf and second.version == premier.version + 1


def test_une_image_sur_un_article_sorti_exige_son_alt(service):
    a = sorti(service)
    with pytest.raises(ArticleInvalide) as e:
        service.depose(a.identifiant, "image", PNG)
    assert "alt" in e.value.erreurs
    service.depose(a.identifiant, "pdf", PDF)  # un PDF n'a pas d'alt
    b = service.lis(a.identifiant)
    c = service.modifie(b.identifiant, b.version, contenu(alt="Un schéma"))
    assert service.depose(c.identifiant, "image", PNG).image


def test_une_image_sur_un_brouillon_sans_alt_est_permise(service):
    a = service.cree(contenu())
    assert service.depose(a.identifiant, "image", PNG).image


def test_enlever_un_fichier_garde_un_article_sorti_valide(service):
    a = service.cree(contenu(alt="Un schéma"))
    a = service.depose(a.identifiant, "image", PNG)
    a = service.programme(a.identifiant, a.version, service._horloge())
    b = service.enleve(a.identifiant, "image")
    assert b.image is None and b.version == a.version + 1
    assert service.fichier_admin(a.identifiant, "image") is None
    assert service.public("cinq-etapes").image is None


def test_enlever_un_fichier_absent_ne_change_pas_la_version(service):
    a = service.cree(contenu())
    assert service.enleve(a.identifiant, "pdf") == a
    with pytest.raises(ValueError):
        service.enleve(a.identifiant, "gif")


def test_deposer_apres_un_changement_concurrent_reessaie(service, depot):
    a = service.cree(contenu())
    reel = depot.depose
    appels = []

    def depose_perime(identifiant, version, *reste):
        appels.append(version)
        if len(appels) == 1:
            depot.ecrit(depot.lis(identifiant), version)  # un autre a modifié l'article entre-temps
        return reel(identifiant, version, *reste)

    depot.depose = depose_perime
    assert service.depose(a.identifiant, "pdf", PDF).pdf
    assert appels == [a.version, a.version + 1]


def test_deposer_renonce_apres_trois_conflits(service, depot):
    a = service.cree(contenu())

    def toujours_perime(*_):
        raise ConflitDeVersion()

    depot.depose = toujours_perime
    with pytest.raises(ConflitDeVersion):
        service.depose(a.identifiant, "pdf", PDF)


def test_la_place_epuisee_remonte(horloge):
    petit = ServiceArticles(DepotArticlesMemoire(total_max=len(PDF)), horloge, assainis)
    a = petit.cree(contenu())
    petit.depose(a.identifiant, "pdf", PDF)
    with pytest.raises(PlaceEpuisee):
        petit.depose(a.identifiant, "image", PNG)


def test_un_fichier_public_seulement_si_son_article_est_sorti(service, horloge):
    a = service.cree(contenu(alt="Un schéma"))
    a = service.depose(a.identifiant, "image", PNG)
    assert service.fichier_public(a.image) is None  # brouillon
    p = service.programme(a.identifiant, a.version, T0 + timedelta(hours=1))
    assert service.fichier_public(p.image) is None  # programmé
    horloge.avance(hours=1)
    assert b"".join(service.fichier_public(p.image).morceaux()) == PNG
    service.retire(p.identifiant, p.version)
    assert service.fichier_public(p.image) is None  # retiré
    assert service.fichier_public("inconnu") is None


def test_une_panne_remonte_telle_quelle(horloge):
    s = ServiceArticles(DepotArticlesMemoire(panne=True), horloge, assainis)
    with pytest.raises(DepotIndisponible):
        s.liste()


def test_morceaux_de_256_kio(service):
    a = service.cree(contenu())
    pdf = b"%PDF-" + b"q" * (MORCEAU * 2)
    service.depose(a.identifiant, "pdf", pdf)
    tranches = list(service.fichier_admin(a.identifiant, "pdf").morceaux())
    assert [len(t) for t in tranches] == [MORCEAU, MORCEAU, 5]
    assert b"".join(tranches) == pdf
