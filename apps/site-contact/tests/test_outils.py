"""L'outil de préparation du compte : le manifeste transmis à kubectl."""

import base64
import importlib.util
import re
from pathlib import Path

import pytest


def charge():
    chemin = Path(__file__).parent.parent / "outils" / "compte_admin.py"
    spec = importlib.util.spec_from_file_location("compte_admin", chemin)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def test_le_manifeste_porte_les_trois_valeurs_encodees_et_rien_d_autre():
    texte = charge().manifeste("admin", "fondateur", "$argon2id$v=19$m=65536,t=3,p=4$abc$def", "SECRETBASE32")
    valeurs = dict(re.findall(r"^  (SITE_ADMIN_\w+): (\S+)$", texte, flags=re.M))
    assert {k: base64.b64decode(v).decode() for k, v in valeurs.items()} == {
        "SITE_ADMIN_IDENTIFIANT": "fondateur",
        "SITE_ADMIN_HACHE": "$argon2id$v=19$m=65536,t=3,p=4$abc$def",
        "SITE_ADMIN_TOTP": "SECRETBASE32",
    }
    assert "name: site-admin" in texte and "namespace: qualitos-site" in texte


def test_le_manifeste_de_la_redaction_nomme_son_secret_et_ses_variables():
    texte = charge().manifeste("redaction", "plume", "$argon2id$v=19$m=65536,t=3,p=4$abc$def", "SECRETBASE32")
    valeurs = dict(re.findall(r"^  (SITE_\w+): (\S+)$", texte, flags=re.M))
    assert {k: base64.b64decode(v).decode() for k, v in valeurs.items()} == {
        "SITE_REDACTION_IDENTIFIANT": "plume",
        "SITE_REDACTION_HACHE": "$argon2id$v=19$m=65536,t=3,p=4$abc$def",
        "SITE_REDACTION_TOTP": "SECRETBASE32",
    }
    assert "name: site-redaction" in texte and "namespace: qualitos-site" in texte


def test_le_role_par_defaut_est_admin_et_un_autre_role_est_refuse():
    outil = charge()
    assert outil.parseur().parse_args(["--identifiant", "x"]).role == "admin"
    assert outil.parseur().parse_args(["--identifiant", "x", "--role", "redaction"]).role == "redaction"
    with pytest.raises(SystemExit):
        outil.parseur().parse_args(["--identifiant", "x", "--role", "autre"])


def test_l_invite_du_mot_de_passe_convient_aux_deux_comptes(monkeypatch):
    outil = charge()
    invites = []
    monkeypatch.setattr(outil.getpass, "getpass", lambda invite: invites.append(invite) or "x" * outil.LONGUEUR_MIN)
    assert outil.demande_mot_de_passe() == "x" * outil.LONGUEUR_MIN
    assert invites[0].startswith("Mot de passe du compte (")
    assert "administration" not in " ".join(invites)
