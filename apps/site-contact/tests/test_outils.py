"""L'outil de préparation du compte : le manifeste transmis à kubectl."""

import base64
import importlib.util
import re
from pathlib import Path


def charge():
    chemin = Path(__file__).parent.parent / "outils" / "compte_admin.py"
    spec = importlib.util.spec_from_file_location("compte_admin", chemin)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def test_le_manifeste_porte_les_trois_valeurs_encodees_et_rien_d_autre():
    texte = charge().manifeste("fondateur", "$argon2id$v=19$m=65536,t=3,p=4$abc$def", "SECRETBASE32")
    valeurs = dict(re.findall(r"^  (SITE_ADMIN_\w+): (\S+)$", texte, flags=re.M))
    assert {k: base64.b64decode(v).decode() for k, v in valeurs.items()} == {
        "SITE_ADMIN_IDENTIFIANT": "fondateur",
        "SITE_ADMIN_HACHE": "$argon2id$v=19$m=65536,t=3,p=4$abc$def",
        "SITE_ADMIN_TOTP": "SECRETBASE32",
    }
    assert "name: site-admin" in texte and "namespace: qualitos-site" in texte
