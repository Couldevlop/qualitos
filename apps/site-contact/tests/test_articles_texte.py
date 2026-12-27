"""Le rendu du texte d'un article : tout est échappé d'abord, la syntaxe ne rend que des balises connues."""

import re
import time

import pytest

from app.articles.texte import rendu


def test_script_echappe():
    html = rendu("<script>alert(1)</script>")
    assert "<script" not in html and "&lt;script&gt;" in html


@pytest.mark.parametrize("texte", [
    "[x](javascript:alert(1))", "[x](javascript:alert)", "[x](//mal.fr)", "[x](/\\mal.fr)",
    'x [x](https://a" onclick="b)', "[x](data:text/html,a)", "[x](http://a.fr)", "[x]()", "[x](/a\x01b)", "[x](https://)", "[x](https://a.fr\t/b)", "[x](https://a.fr\n/b)",
])
def test_liens_dangereux_sans_balise_ni_attribut_actif(texte):
    html = rendu(texte)
    assert "<a" not in html and "href" not in html and 'onclick="' not in html
    assert "[x]" in html  # reste visible tel que saisi


def test_titres_listes_gras_liens():
    html = rendu("## Un titre\n\nPara **fort** et [devis](/devis.html).\n\n- un\n- deux **gras**\n- [site](https://qualitos.fr/x)")
    assert "<h2>Un titre</h2>" in html
    assert "<strong>fort</strong>" in html
    assert '<a href="/devis.html">devis</a>' in html
    assert "<ul>" in html and "<li>un</li>" in html and "<li>deux <strong>gras</strong></li>" in html
    assert '<a href="https://qualitos.fr/x" rel="noopener noreferrer">site</a>' in html


def test_gras_et_liens_dans_un_titre():
    html = rendu("## Un **titre** avec [lien](/a)")
    assert html == '<h2>Un <strong>titre</strong> avec <a href="/a">lien</a></h2>'


def test_gras_dans_le_libelle_dun_lien():
    assert '<a href="/a"><strong>x</strong></a>' in rendu("[**x**](/a)")


def test_la_syntaxe_non_reconnue_reste_visible():
    assert rendu("**non fermé") == "<p>**non fermé</p>"
    assert rendu("##sans espace") == "<p>##sans espace</p>"
    assert rendu("## ") == "<p>##</p>"
    assert rendu("-sans espace") == "<p>-sans espace</p>"


def test_caracteres_conserves_et_sauts_de_ligne():
    html = rendu("L’été à Paris 😀\r\nsuite\r\n\r\nAutre")
    assert "L’été à Paris 😀" in html and "\r" not in html
    assert html == "<p>L’été à Paris 😀<br>\nsuite</p>\n<p>Autre</p>"


def test_esperluette_et_guillemets_echappes():
    html = rendu("[a](https://x.fr/?a=1&b=2)")
    assert 'href="https://x.fr/?a=1&amp;b=2"' in html
    assert rendu('a & b <i> "q"') == "<p>a &amp; b &lt;i&gt; &quot;q&quot;</p>"


def test_une_liste_suit_un_paragraphe_sans_ligne_vide():
    assert rendu("Intro\n- un") == "<p>Intro</p>\n<ul>\n<li>un</li>\n</ul>"
    assert rendu("- un\nSuite") == "<ul>\n<li>un</li>\n</ul>\n<p>Suite</p>"


def test_vide():
    assert rendu("") == "" and rendu(" \n\n ") == ""


def test_aucune_balise_hors_liste_blanche_quoi_quil_arrive():
    hostile = "<img src=x onerror=1>\n## <b>t</b>\n- <i>\n[<u>](/a)\n**<s>**"
    balises = set(re.findall(r"</?([a-z0-9]+)", rendu(hostile)))
    assert balises <= {"p", "br", "h2", "ul", "li", "strong", "a"}


@pytest.mark.parametrize("hostile", [
    "[" * 30_000, "[a](" * 7_500, "[a]" * 10_000, "**" * 15_000, "**a" * 10_000, "*a**" * 7_500,
    "[" + "a" * 29_998 + "]", "[a](" + "b" * 29_990, "[a](https://" + "x" * 29_000,
    "- " * 15_000, "## " * 10_000, "\n" * 30_000, "- a\n" * 7_500, "[**" * 10_000,
    "[**a**](/a) " * 2_500, "&" * 30_000,
])
def test_texte_hostile_rendu_en_moins_dune_seconde(hostile):
    debut = time.perf_counter()
    rendu(hostile)
    assert time.perf_counter() - debut < 1.0
