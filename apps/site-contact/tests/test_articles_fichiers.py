"""Le type d'un fichier se lit à ses premiers octets, jamais à son nom ni à ce qu'annonce le navigateur."""

import pytest

from app.articles.fichiers import TAILLE_MAX, FichierRefuse, type_du_fichier

PNG = b"\x89PNG\r\n\x1a\n" + b"0" * 20
JPEG = b"\xff\xd8\xff\xe0" + b"0" * 20
PDF = b"%PDF-1.7\n" + b"0" * 20


def test_formats_reconnus():
    assert type_du_fichier(PNG, "image") == "image/png"
    assert type_du_fichier(JPEG, "image") == "image/jpeg"
    assert type_du_fichier(PDF, "pdf") == "application/pdf"


@pytest.mark.parametrize("octets", [
    b"<svg xmlns='http://www.w3.org/2000/svg'/>", b"<!doctype html><script>", b"GIF89a" + b"0" * 20,
    PDF, b"",
])
def test_images_refusees(octets):
    with pytest.raises(FichierRefuse):
        type_du_fichier(octets, "image")


@pytest.mark.parametrize("octets", [PNG, JPEG, b"", b"  %PDF-1.7"])
def test_pdf_refuses(octets):
    with pytest.raises(FichierRefuse):
        type_du_fichier(octets, "pdf")


def test_la_taille_maximale_passe_et_un_octet_de_plus_est_refuse():
    assert TAILLE_MAX == {"image": 2 * 1024 * 1024, "pdf": 10 * 1024 * 1024}
    image = PNG + b"0" * (TAILLE_MAX["image"] - len(PNG))
    assert type_du_fichier(image, "image") == "image/png"
    with pytest.raises(FichierRefuse):
        type_du_fichier(image + b"0", "image")
    pdf = PDF + b"0" * (TAILLE_MAX["pdf"] - len(PDF))
    assert type_du_fichier(pdf, "pdf") == "application/pdf"
    with pytest.raises(FichierRefuse):
        type_du_fichier(pdf + b"0", "pdf")


def test_genre_inconnu():
    with pytest.raises(ValueError):
        type_du_fichier(PNG, "video")
