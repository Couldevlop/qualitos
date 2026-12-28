"""Le texte mis en forme : ce qui entre en base, ce qui n'y entre jamais, et l'ancien format converti."""

import re
import uuid
from html.parser import HTMLParser
from pathlib import Path

import pytest

from app.articles.assainissement import assainis
from app.articles.conversion import convertis
from app.articles.texte_riche import ATTRIBUTS, BALISES, CLASSES, adresse_admise, lis

IMAGE = str(uuid.uuid4())
RICHE = (
    '<h2 class="aligne-centre">Titre</h2><h3 class="retrait-2">Sous-titre</h3><h4>Troisième</h4>'
    '<p class="aligne-justifie retrait-1"><strong>gras</strong> <em>i</em> <u>s</u> <s>b</s>'
    ' <span class="couleur-orange">c</span> <mark class="fond-bleu">f</mark><br>suite</p>'
    '<ul><li><p>un</p><ol start="3"><li><p>deux</p></li></ol></li></ul>'
    '<blockquote><p>cité</p></blockquote><hr>'
    '<p><a href="https://exemple.fr/a?b=1&amp;c=2" rel="noopener noreferrer">lien</a></p>'
    f'<figure class="taille-moyenne position-gauche"><img src="/articles/fichiers/{IMAGE}" alt="Un &quot;mot&quot;">'
    '<figcaption>Légende</figcaption></figure>'
    '<table><tbody><tr><th colspan="2">A</th></tr><tr><td>1</td><td rowspan="2">2</td></tr></tbody></table>'
)

ATTAQUES = [
    "<script>alert(1)</script>", "<SCRIPT SRC=//x.fr/x.js></SCRIPT>", "<scr<script>ipt>alert(1)</scr</script>ipt>",
    "<p onclick=alert(1)>x</p>", "<img src=x onerror=alert(1)>", "<svg onload=alert(1)><circle/></svg>",
    "<svg><script>alert(1)</script></svg>", "<math><mi xlink:href=javascript:alert(1)>x</mi></math>",
    "<iframe src=https://x.fr></iframe>", "<iframe srcdoc='<script>alert(1)</script>'></iframe>",
    "<object data=x></object><embed src=x>", "<form action=https://x.fr><input name=a><button>x</button></form>",
    "<style>*{background:url(https://x.fr)}</style>", "<link rel=stylesheet href=https://x.fr>",
    "<meta http-equiv=refresh content='0;url=https://x.fr'>", "<base href=https://x.fr>",
    "<p style='position:fixed'>x</p>", "<p id=redaction name=csrf>x</p>",
    "<a href=javascript:alert(1)>x</a>", "<a href='&#106;avascript:alert(1)'>x</a>", "<a href='java\tscript:alert(1)'>x</a>",
    "<a href=data:text/html,x>x</a>", "<a href=http://x.fr>x</a>", "<a href=//x.fr>x</a>", "<a href='/\\x.fr'>x</a>",
    "<a href='https://x.fr' target=_top onmouseover=alert(1)>x</a>",
    "<noscript><p title='</noscript><img src=x onerror=alert(1)>'></noscript>",
    "<template><img src=x onerror=alert(1)></template>", "<!--><img src=x onerror=alert(1)>-->",
    "<![CDATA[<img src=x onerror=alert(1)>]]>", "</textarea><script>alert(1)</script>", "</div></div><script>1</script>",
    "<table><td background=javascript:alert(1)>x</td></table>", "<video src=x onerror=alert(1)></video>",
    "<figure class='taille-pleine bandeau'><img src='https://x.fr/pixel.png' alt=x></figure>",
    "<span class='couleur-marine publier'>x</span>", "<td colspan=1000000>x</td>",
]


class Inventaire(HTMLParser):
    """Relit le résultat comme un navigateur le ferait et refuse tout ce qui n'est pas dans la liste."""

    def handle_starttag(self, tag, attrs):
        assert tag in BALISES, tag
        for nom, valeur in attrs:
            if nom == "class":
                assert set(valeur.split()) <= CLASSES.get(tag, set()), valeur
            elif nom == "rel":
                assert (tag, valeur) == ("a", "noopener noreferrer")
            else:
                assert nom in ATTRIBUTS.get(tag, ()), f"{tag} {nom}"
            if nom == "href":
                assert adresse_admise(valeur), valeur
            if nom == "src":
                assert re.fullmatch(r"/articles/fichiers/[0-9a-f-]{36}", valeur), valeur

    def handle_comment(self, data):
        raise AssertionError("commentaire")


def test_tout_ce_que_l_editeur_sait_faire_passe_sans_changer():
    assert assainis(RICHE) == RICHE


@pytest.mark.parametrize("attaque", ATTAQUES)
def test_rien_d_actif_ne_passe(attaque):
    for html in (attaque, f"<p>avant {attaque} après</p>", f"<table><tbody><tr><td>{attaque}</td></tr></tbody></table>"):
        propre = assainis(html)
        Inventaire().feed(propre)
        # Rejoué, il ne change plus : rien ne se recompose à la seconde lecture.
        assert assainis(propre) == propre


def test_l_adresse_d_une_image_de_l_administration_devient_celle_du_public():
    admin = f"/api/contact/admin/articles/redaction/{uuid.uuid4()}/images/{IMAGE}"
    assert f'src="/articles/fichiers/{IMAGE}"' in assainis(f'<img src="{admin}" alt="x">')


def test_la_lecture_compte_les_caracteres_vus_et_les_images():
    lecture = lis(RICHE)
    assert lecture.visible.startswith("TitreSous-titre") and "<" not in lecture.visible
    assert [(i.identifiant, i.alt) for i in lecture.images] == [(IMAGE, 'Un "mot"')]


@pytest.mark.parametrize("adresse, admise", [
    ("https://a.fr", True), ("/devis.html", True), ("https://", False), ("", False), ("a.html", False),
    ("//a.fr", False), ("/\\a.fr", False), ("https://a.fr/ b", False), ("mailto:a@b.fr", False),
])
def test_les_adresses_admises(adresse, admise):
    assert adresse_admise(adresse) is admise


def test_chaque_classe_admise_est_dessinee_par_la_feuille_du_site():
    feuille = Path(__file__).parents[2] / "site" / "styles.css"
    if not feuille.exists():
        pytest.skip("la feuille du site n'est pas dans cet environnement")
    css = feuille.read_text(encoding="utf-8")
    # Ces valeurs sont celles d'une figure sans réglage : la règle de base les dessine.
    par_defaut = {"taille-pleine", "position-centre"}
    absentes = {c for classes in CLASSES.values() for c in classes if f".{c} " not in css and f".{c}:" not in css}
    assert absentes <= par_defaut


# --- l'ancienne syntaxe ------------------------------------------------------------

ANCIEN = """Une **introduction** avec un [lien](https://exemple.fr/a?b=1&c=2).
Deuxième ligne <non balisée> & « guillemets ».

## Une partie

- premier
- **second**

### Une sous-partie

Fin."""


def test_un_ancien_article_se_convertit_sans_perte():
    html = convertis(ANCIEN)
    Inventaire().feed(html)
    assert assainis(html) == html
    for attendu in ("<strong>introduction</strong>", "<h2>Une partie</h2>", "<li>premier</li>", "<li><strong>second</strong></li>",
                    'href="https://exemple.fr/a?b=1&amp;c=2"', "&lt;non balisée&gt; &amp; « guillemets »"):
        assert attendu in html, attendu
    sans_signes = re.sub(r"\(https[^)]*\)|[#*\[\]\s-]", "", ANCIEN)
    assert re.sub(r"[\s-]", "", lis(html).visible).replace("#", "") == sans_signes


def test_un_ancien_texte_hostile_reste_du_texte():
    html = convertis("<script>alert(1)</script> <img src=x onerror=1>")
    Inventaire().feed(html)
    assert "&lt;script&gt;" in html
