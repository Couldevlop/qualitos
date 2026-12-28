"""Le dépôt PostgreSQL des articles, contre une vraie base."""

import threading
import uuid
from dataclasses import replace
from datetime import datetime, timedelta, timezone

import psycopg
import pytest

from app.articles.domaine import (
    PAR_PAGE, AdresseDejaPrise, ArticleIntrouvable, ArticleInvalide, ConflitDeVersion, Contenu, PlaceEpuisee,
)
from app.articles.fichiers import MORCEAU
from app.articles.infrastructure import CLE_VERROU, DepotArticlesPostgres
from app.base import Base, ReglagesBase
from app.erreurs import DepotIndisponible

T0 = datetime(2027, 1, 12, 7, 30, tzinfo=timezone.utc)
PNG = b"\x89PNG\r\n\x1a\n" + b"x" * 100
PDF = b"%PDF-1.7\n" + b"y" * 100


def contenu(**modifs):
    base = dict(titre="Cinq étapes pour un audit", adresse="cinq-etapes", resume="Un résumé.",
                auteur="Waopron COULIBALY", texte="Du texte.", alt="Un schéma", video="https://youtu.be/x")
    base.update(modifs)
    return Contenu(**base)


@pytest.fixture
def depot(base):
    return DepotArticlesPostgres(base)


def sorti(depot, quand=T0, **modifs):
    a = depot.cree(contenu(**modifs))
    return depot.ecrit(replace(a, publie_le=quand), a.version)


def test_un_article_cree_se_relit_a_l_identique(depot):
    a = depot.cree(contenu())
    assert a.version == 1 and a.publie_le is None and not a.retire and a.image is None and a.pdf is None
    assert depot.lis(a.identifiant) == a
    assert a.contenu == contenu()
    b = depot.ecrit(replace(a, publie_le=T0, retire=True, contenu=contenu(titre="Autre")), 1)
    assert (b.version, b.publie_le, b.retire, b.contenu.titre) == (2, T0, True, "Autre")
    assert depot.lis(a.identifiant) == b


def test_deux_brouillons_sans_adresse_sont_acceptes(depot):
    a = depot.cree(contenu(adresse=""))
    b = depot.cree(contenu(adresse=""))
    assert a.identifiant != b.identifiant and a.contenu.adresse == "" == b.contenu.adresse


def test_adresse_deja_prise(depot):
    depot.cree(contenu())
    with pytest.raises(AdresseDejaPrise):
        depot.cree(contenu())
    b = depot.cree(contenu(adresse="autre"))
    with pytest.raises(AdresseDejaPrise):
        depot.ecrit(replace(b, contenu=contenu()), b.version)
    assert depot.lis(b.identifiant) == b  # l'écriture refusée n'a rien changé


def test_une_ecriture_sous_une_version_perimee_est_refusee(depot):
    a = depot.cree(contenu())
    depot.ecrit(replace(a, contenu=contenu(titre="Premier")), a.version)
    with pytest.raises(ConflitDeVersion):
        depot.ecrit(replace(a, contenu=contenu(titre="Second")), a.version)
    assert depot.lis(a.identifiant).contenu.titre == "Premier"


def test_un_identifiant_inconnu_ou_mal_forme(depot):
    inconnu = str(uuid.uuid4())
    assert depot.lis("pas-un-uuid") is None and depot.lis(inconnu) is None
    a = depot.cree(contenu())
    for faux in ("pas-un-uuid", inconnu):
        with pytest.raises(ArticleIntrouvable):
            depot.ecrit(replace(a, identifiant=faux), 1)
        with pytest.raises(ArticleIntrouvable):
            depot.supprime(faux, 1, T0)
        with pytest.raises(ArticleIntrouvable):
            depot.depose(faux, 1, "pdf", "application/pdf", PDF)
        with pytest.raises(ArticleIntrouvable):
            depot.enleve(faux, "pdf")
        assert depot.fichier_admin(faux, "pdf") is None
    assert depot.fichier_public("pas-un-uuid", T0) is None
    assert depot.fichier_public(inconnu, T0) is None


def test_la_liste_met_les_brouillons_puis_les_plus_recents(depot):
    ancien = sorti(depot, T0, adresse="a")
    recent = sorti(depot, T0 + timedelta(days=1), adresse="b")
    brouillon = depot.cree(contenu(adresse="c"))
    assert [a.identifiant for a in depot.liste()] == [brouillon.identifiant, recent.identifiant, ancien.identifiant]


def test_les_publics_filtrent_la_date_et_le_retrait(depot):
    sorti(depot, T0 + timedelta(hours=1), adresse="futur")
    retire = sorti(depot, T0 - timedelta(days=1), adresse="retire")
    depot.ecrit(replace(retire, retire=True), retire.version)
    depot.cree(contenu(adresse="brouillon"))
    visible = sorti(depot, T0, adresse="visible")
    assert [a.identifiant for a in depot.tous_publics(T0)] == [visible.identifiant]
    assert depot.public("visible", T0).identifiant == visible.identifiant
    for adresse in ("futur", "retire", "brouillon", "", "inconnue"):
        assert depot.public(adresse, T0) is None
    assert depot.public("futur", T0 + timedelta(hours=1)) is not None  # la seconde exacte compte
    assert depot.tous_publics(T0 + timedelta(hours=1))[0].contenu.adresse == "futur"


def test_ordre_et_pagination_12_plus_1(depot):
    assert depot.publics(T0, 1) == ([], 1)
    ids = [sorti(depot, T0 - timedelta(days=i), adresse=f"a{i}").identifiant for i in range(PAR_PAGE + 1)]
    page1, pages = depot.publics(T0, 1)
    page2, _ = depot.publics(T0, 2)
    assert pages == 2
    assert [a.identifiant for a in page1] == ids[:PAR_PAGE] and [a.identifiant for a in page2] == ids[PAR_PAGE:]
    assert depot.publics(T0, 3) == ([], 2) and depot.publics(T0, 0) == ([], 2)


def test_a_date_egale_l_identifiant_departage(depot):
    ids = sorted(sorti(depot, T0, adresse=f"a{i}").identifiant for i in range(3))
    assert [a.identifiant for a in depot.tous_publics(T0)] == ids


def test_supprimer_emporte_les_fichiers(depot, base):
    a = depot.cree(contenu())
    depot.depose(a.identifiant, 1, "pdf", "application/pdf", PDF)
    with pytest.raises(ConflitDeVersion):
        depot.supprime(a.identifiant, 1, T0)  # la version est passée à 2 avec le dépôt
    depot.supprime(a.identifiant, 2, T0)
    assert depot.lis(a.identifiant) is None
    with base.connexion() as cnx:
        assert cnx.execute("SELECT count(*) FROM articles_fichiers").fetchone()[0] == 0


def test_un_fichier_de_600_kio_est_rendu_en_3_morceaux_identiques(depot):
    original = b"%PDF-" + bytes(range(256)) * ((600 * 1024) // 256)
    a = depot.cree(contenu())
    b = depot.depose(a.identifiant, 1, "pdf", "application/pdf", original)
    f = depot.fichier_admin(a.identifiant, "pdf")
    tranches = list(f.morceaux())
    assert [len(t) for t in tranches] == [MORCEAU, MORCEAU, len(original) - 2 * MORCEAU]
    assert b"".join(tranches) == original
    assert (f.identifiant, f.taille, f.type_mime, f.nom) == (b.pdf, len(original), "application/pdf", "cinq-etapes.pdf")
    assert b"".join(f.morceaux()) == original  # relisible


def test_morceaux_s_arrete_si_le_fichier_disparait(depot):
    a = depot.cree(contenu())
    depot.depose(a.identifiant, 1, "pdf", "application/pdf", b"%PDF-" + b"z" * (MORCEAU * 2))
    it = depot.fichier_admin(a.identifiant, "pdf").morceaux()
    assert len(next(it)) == MORCEAU
    depot.enleve(a.identifiant, "pdf")
    with pytest.raises(DepotIndisponible):
        next(it)


def test_morceaux_ne_garde_aucune_connexion_ouverte_entre_deux_morceaux(depot, base):
    a = depot.cree(contenu())
    depot.depose(a.identifiant, 1, "pdf", "application/pdf", b"%PDF-" + b"z" * (MORCEAU * 2))
    it = depot.fichier_admin(a.identifiant, "pdf").morceaux()
    next(it)
    with base.connexion() as cnx:
        sessions = cnx.execute("SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() "
                               "AND pid <> pg_backend_pid() AND state <> 'idle'").fetchone()[0]
        en_transaction = cnx.execute("SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() "
                                     "AND pid <> pg_backend_pid() AND state LIKE 'idle in transaction%'"
                                     ).fetchone()[0]
    assert sessions == 0 and en_transaction == 0
    assert len(list(it)) == 2


def test_remplacer_un_fichier_supprime_l_ancien_et_change_l_identifiant(depot, base):
    a = depot.cree(contenu())
    b = depot.depose(a.identifiant, 1, "image", "image/png", PNG)
    c = depot.depose(a.identifiant, 2, "image", "image/jpeg", b"\xff\xd8\xff" + b"j" * 50)
    assert c.image != b.image and c.version == 3
    assert depot.fichier_admin(a.identifiant, "image").nom == "cinq-etapes.jpg"
    with base.connexion() as cnx:
        assert cnx.execute("SELECT count(*) FROM articles_fichiers").fetchone()[0] == 1


def test_deposer_sous_une_version_perimee(depot):
    a = depot.cree(contenu())
    depot.depose(a.identifiant, 1, "pdf", "application/pdf", PDF)
    with pytest.raises(ConflitDeVersion):
        depot.depose(a.identifiant, 1, "image", "image/png", PNG)
    assert depot.lis(a.identifiant).image is None


def test_le_depassement_du_total_est_refuse_et_l_ancien_fichier_reste(base):
    depot = DepotArticlesPostgres(base, total_max=len(PDF) + len(PNG))
    a = depot.cree(contenu(adresse="a"))
    b = depot.cree(contenu(adresse="b"))
    a = depot.depose(a.identifiant, 1, "pdf", "application/pdf", PDF)
    b = depot.depose(b.identifiant, 1, "image", "image/png", PNG)  # le total est atteint pile
    gros = b"%PDF-" + b"g" * len(PDF)
    with pytest.raises(PlaceEpuisee):
        depot.depose(a.identifiant, a.version, "pdf", "application/pdf", gros)
    apres = depot.lis(a.identifiant)
    assert apres == a  # ni version ni fichier n'ont bougé
    assert b"".join(depot.fichier_admin(a.identifiant, "pdf").morceaux()) == PDF
    # Remplacer par plus petit déduit l'ancien : cela passe.
    assert depot.depose(a.identifiant, a.version, "pdf", "application/pdf", b"%PDF-1").pdf != a.pdf


def test_enlever_un_fichier(depot):
    a = depot.cree(contenu())
    a = depot.depose(a.identifiant, 1, "image", "image/png", PNG)
    b = depot.enleve(a.identifiant, "image")
    assert b.image is None and b.version == a.version + 1
    assert depot.fichier_admin(a.identifiant, "image") is None
    assert depot.enleve(a.identifiant, "image") == b  # déjà absent : rien ne bouge


def test_un_fichier_public_seulement_si_son_article_est_sorti(depot):
    a = depot.cree(contenu())
    a = depot.depose(a.identifiant, 1, "image", "image/png", PNG)
    assert depot.fichier_public(a.image, T0) is None
    a = depot.ecrit(replace(a, publie_le=T0 + timedelta(hours=1)), a.version)
    assert depot.fichier_public(a.image, T0) is None
    f = depot.fichier_public(a.image, T0 + timedelta(hours=1))
    assert b"".join(f.morceaux()) == PNG and f.nom == "cinq-etapes.png"
    depot.ecrit(replace(a, retire=True), a.version)
    assert depot.fichier_public(a.image, T0 + timedelta(hours=1)) is None


def test_le_nom_d_un_fichier_de_brouillon_sans_adresse(depot):
    a = depot.cree(contenu(adresse=""))
    depot.depose(a.identifiant, 1, "pdf", "application/pdf", PDF)
    assert depot.fichier_admin(a.identifiant, "pdf").nom == "article.pdf"


def test_les_lectures_de_listes_ne_chargent_jamais_les_octets(base):
    requetes = []

    class Espion:
        def __init__(self, cnx):
            self._cnx = cnx

        def execute(self, requete, *a, **k):
            requetes.append(str(requete) if not hasattr(requete, "as_string") else requete.as_string())
            return self._cnx.execute(requete, *a, **k)

        def __getattr__(self, nom):
            return getattr(self._cnx, nom)

    class BaseEspion(Base):
        def connexion(self):
            parent = super().connexion()

            class Ctx:
                def __enter__(self_):
                    return Espion(parent.__enter__())

                def __exit__(self_, *e):
                    return parent.__exit__(*e)
            return Ctx()

    depot = DepotArticlesPostgres(BaseEspion(base._reglages))
    a = depot.depose(depot.cree(contenu()).identifiant, 1, "image", "image/png", PNG)
    depot.ecrit(replace(a, publie_le=T0), a.version)
    requetes.clear()
    depot.lis(a.identifiant)
    depot.liste()
    depot.public("cinq-etapes", T0)
    depot.publics(T0, 1)
    depot.tous_publics(T0)
    assert requetes and not [r for r in requetes if "octets" in r]


def test_le_schema_se_pose_deux_fois(base):
    a = DepotArticlesPostgres(base).cree(contenu())
    neuve = Base(base._reglages)  # un autre processus : le schéma est rejoué sur la base déjà peuplée
    assert DepotArticlesPostgres(neuve).lis(a.identifiant) == a


def test_une_panne_devient_depot_indisponible(base):
    r = base._reglages
    mort = Base(ReglagesBase(hote=r.hote, base=r.base, utilisateur=r.utilisateur,
                             mot_de_passe=r.mot_de_passe, port=1))
    depot = DepotArticlesPostgres(mort)
    for appel in (lambda: depot.cree(contenu()), lambda: depot.lis(str(uuid.uuid4())), depot.liste,
                  lambda: depot.publics(T0, 1), lambda: depot.tous_publics(T0)):
        with pytest.raises(DepotIndisponible):
            appel()


# --- concurrence -------------------------------------------------------------

def test_un_depot_attend_le_verrou_du_total(base):
    depot = DepotArticlesPostgres(base)
    a = depot.cree(contenu())
    termine = threading.Event()

    def deposer():
        depot.depose(a.identifiant, 1, "pdf", "application/pdf", PDF)
        termine.set()

    r = base._reglages
    with psycopg.connect(host=r.hote, port=r.port, dbname=r.base, user=r.utilisateur, password=r.mot_de_passe) as cnx:
        cnx.execute("SELECT pg_advisory_xact_lock(%s)", (CLE_VERROU,))
        fil = threading.Thread(target=deposer)
        fil.start()
        assert not termine.wait(0.7)  # tant que le verrou est tenu, le dépôt n'avance pas
    assert termine.wait(5)
    fil.join()


def test_deux_depots_simultanes_ne_passent_pas_tous_les_deux(base):
    # Le plafond n'admet qu'un seul des deux fichiers : sans sérialisation, chacun
    # verrait un total vide et les deux passeraient.
    depot = DepotArticlesPostgres(base, total_max=len(PDF) + 10)
    for tour in range(10):
        ids = [depot.cree(contenu(adresse=f"t{tour}-{i}")).identifiant for i in range(2)]
        barriere = threading.Barrier(2)
        issues = []

        def deposer(identifiant):
            barriere.wait()
            try:
                depot.depose(identifiant, 1, "pdf", "application/pdf", PDF)
                issues.append("ok")
            except PlaceEpuisee:
                issues.append("plein")

        fils = [threading.Thread(target=deposer, args=(i,)) for i in ids]
        for f in fils:
            f.start()
        for f in fils:
            f.join()
        assert sorted(issues) == ["ok", "plein"]
        with base.connexion() as cnx:
            cnx.execute("DELETE FROM articles")  # repart d'un total vide au tour suivant


def test_supprimer_refuse_un_article_dont_la_date_est_passee(depot):
    a = depot.cree(contenu())
    a = depot.ecrit(replace(a, publie_le=T0 + timedelta(hours=1)), a.version)
    with pytest.raises(ArticleInvalide):
        depot.supprime(a.identifiant, a.version, T0 + timedelta(hours=2))  # la date a passé entre-temps
    assert depot.lis(a.identifiant) == a
    retire = depot.ecrit(replace(a, retire=True), a.version)
    with pytest.raises(ArticleInvalide):
        depot.supprime(retire.identifiant, retire.version, T0 + timedelta(hours=2))
    depot.supprime(retire.identifiant, retire.version, T0)  # encore programmé à cet instant
    assert depot.lis(a.identifiant) is None


# --- images du texte (ADR 0180) ------------------------------------------------------

def image(identifiant):
    return f'<p>x</p><figure><img src="/articles/fichiers/{identifiant}" alt="a"></figure>'


def vieillit(base, jours=2):
    with base.connexion() as cnx:
        cnx.execute("UPDATE articles_images SET citee_le = citee_le - make_interval(days => %s)", (jours,))


def test_une_image_du_texte_n_est_publique_que_citee_par_un_article_sorti(depot):
    a, b = depot.cree(contenu()), depot.cree(contenu(adresse="autre"))
    i = depot.depose_image(a.identifiant, "image/png", PNG)
    assert depot.lis(a.identifiant).images == frozenset({i}) and depot.lis(a.identifiant).version == 1
    assert b"".join(depot.image_admin(a.identifiant, i).morceaux()) == PNG
    assert depot.image_admin(b.identifiant, i) is None and depot.image_admin(a.identifiant, "x") is None
    a = depot.ecrit(replace(a, contenu=contenu(texte=image(i))), 1)
    assert depot.fichier_public(i, T0) is None
    a = depot.ecrit(replace(a, publie_le=T0), a.version)
    assert depot.fichier_public(i, T0 - timedelta(seconds=1)) is None
    f = depot.fichier_public(i, T0)
    assert (f.nom, f.type_mime, b"".join(f.morceaux())) == ("cinq-etapes.png", "image/png", PNG)
    a = depot.ecrit(replace(a, contenu=contenu()), a.version)
    assert depot.fichier_public(i, T0) is None
    depot.ecrit(replace(a, contenu=contenu(texte=image(i)), retire=True), a.version)
    assert depot.fichier_public(i, T0) is None


def test_une_image_oubliee_s_efface_un_jour_apres_sa_derniere_citation(depot, base):
    a = depot.cree(contenu())
    citee, oubliee = (depot.depose_image(a.identifiant, "image/png", PNG) for _ in range(2))
    a = depot.ecrit(replace(a, contenu=contenu(texte=image(citee))), 1)
    assert depot.lis(a.identifiant).images == {citee, oubliee}
    vieillit(base)
    # `citee` sort du texte : son délai repart de maintenant ; `oubliee` l'a épuisé.
    a = depot.ecrit(replace(a, contenu=contenu()), a.version)
    assert a.images == {citee}
    vieillit(base)
    neuve = depot.depose_image(a.identifiant, "image/png", PNG)
    assert depot.lis(a.identifiant).images == {neuve}


def test_les_images_du_texte_ont_leur_nombre_et_partagent_la_place_commune(base):
    depot = DepotArticlesPostgres(base, total_max=len(PNG) * 21)
    a, b = depot.cree(contenu()), depot.cree(contenu(adresse="autre"))
    for _ in range(20):
        depot.depose_image(a.identifiant, "image/png", PNG)
    with pytest.raises(ArticleInvalide):
        depot.depose_image(a.identifiant, "image/png", PNG)
    depot.depose(b.identifiant, 1, "image", "image/png", PNG)
    with pytest.raises(PlaceEpuisee):
        depot.depose_image(b.identifiant, "image/png", PNG)
    with pytest.raises(ArticleIntrouvable):
        depot.depose_image(str(uuid.uuid4()), "image/png", PNG)
    depot.supprime(a.identifiant, 1, T0)
    with base.connexion() as cnx:
        assert cnx.execute("SELECT count(*) FROM articles_images").fetchone() == (0,)


def test_le_dernier_public(depot):
    assert depot.dernier_public(T0) is None
    un = sorti(depot, T0 - timedelta(days=1), adresse="un")
    sorti(depot, T0 + timedelta(days=1), adresse="demain")
    depot.cree(contenu(adresse="brouillon"))
    assert depot.dernier_public(T0) == un


# --- conversion des anciens articles ---------------------------------------------------

def ancien(base, texte="## Partie\n\nDu **gras**."):
    """Un article tel que la version précédente du service l'écrivait."""
    with base.connexion() as cnx:
        return str(cnx.execute("INSERT INTO articles (adresse, titre, resume, auteur, texte, alt, video) "
                               "VALUES (%s, 'T', 'R', '', %s, '', '') RETURNING id", (None, texte)).fetchone()[0])


def test_la_conversion_garde_l_original_et_ne_se_fait_qu_une_fois(base):
    depot = DepotArticlesPostgres(base)
    i = ancien(base)
    # Écrit par l'ancienne version pendant le déploiement : lisible sans attendre.
    attendu = "<h2>Partie</h2>"
    assert depot.lis(i).contenu.texte.startswith(attendu) and depot.lis(i).version == 1
    relu = Base(base.reglages) if hasattr(base, "reglages") else Base(base._reglages)
    depot = DepotArticlesPostgres(relu)
    a = depot.lis(i)
    assert a.contenu.texte.startswith(attendu) and "<strong>gras</strong>" in a.contenu.texte and a.version == 2
    a = depot.ecrit(replace(a, contenu=replace(a.contenu, texte="<p>Neuf</p>")), 2)
    encore = Base(relu.reglages) if hasattr(relu, "reglages") else Base(relu._reglages)
    assert DepotArticlesPostgres(encore).lis(i) == a
    with encore.connexion() as cnx:
        assert cnx.execute("SELECT texte FROM articles WHERE id = %s", (i,)).fetchone() == ("## Partie\n\nDu **gras**.",)
