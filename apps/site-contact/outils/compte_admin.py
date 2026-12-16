"""Prépare le compte d'administration du site : empreinte Argon2id et secret TOTP.

À lancer par le titulaire du compte, sur son poste ou sur le nœud, jamais en CI :

    python -m pip install argon2-cffi pyotp        # qrcode, facultatif, pour un QR à l'écran
    python apps/site-contact/outils/compte_admin.py --identifiant <identifiant> --creer

Le mot de passe est saisi deux fois, sans écho, et n'est ni affiché ni écrit
nulle part : seule son empreinte Argon2id quitte ce script. Le secret TOTP est
tiré ici, montré UNE fois (adresse otpauth:// et, si le paquet `qrcode` est
présent, QR code dans le terminal) pour être enregistré dans une application
d'authentification, puis transmis au secret Kubernetes.

Avec --creer, le secret `site-admin` du namespace qualitos-site est créé ou
remplacé par `kubectl apply`, les valeurs passant par l'entrée standard : rien
ne reste dans l'historique du shell. Sans --creer, le script s'arrête après
avoir montré le QR et ne transmet rien.

Rien de ce que ce script produit ne doit être versionné ni collé dans un ticket.
"""

from __future__ import annotations

import argparse
import base64
import getpass
import subprocess
import sys

LONGUEUR_MIN = 16


def demande_mot_de_passe() -> str:
    while True:
        premier = getpass.getpass(f"Mot de passe d'administration ({LONGUEUR_MIN} caractères au moins) : ")
        if len(premier) < LONGUEUR_MIN:
            print(f"Trop court : {LONGUEUR_MIN} caractères au moins.", file=sys.stderr)
            continue
        if getpass.getpass("Le même, une seconde fois : ") != premier:
            print("Les deux saisies diffèrent.", file=sys.stderr)
            continue
        return premier


def montre_qr(uri: str) -> None:
    try:
        import qrcode  # type: ignore[import-not-found]
    except ImportError:
        print("(paquet qrcode absent : saisissez l'adresse ci-dessus dans l'application)")
        return
    qr = qrcode.QRCode(border=1)
    qr.add_data(uri)
    qr.print_ascii(invert=True)


def manifeste(identifiant: str, hache: str, secret: str) -> str:
    def b64(texte: str) -> str:
        return base64.b64encode(texte.encode("utf-8")).decode("ascii")

    return (
        "apiVersion: v1\nkind: Secret\nmetadata:\n  name: site-admin\n  namespace: qualitos-site\n"
        "type: Opaque\ndata:\n"
        f"  SITE_ADMIN_IDENTIFIANT: {b64(identifiant)}\n"
        f"  SITE_ADMIN_HACHE: {b64(hache)}\n"
        f"  SITE_ADMIN_TOTP: {b64(secret)}\n"
    )


def main() -> int:
    from argon2 import PasswordHasher
    import pyotp

    parseur = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parseur.add_argument("--identifiant", required=True)
    parseur.add_argument("--creer", action="store_true",
                         help="crée ou remplace le secret site-admin avec kubectl")
    args = parseur.parse_args()

    hache = PasswordHasher().hash(demande_mot_de_passe())
    secret = pyotp.random_base32(32)
    uri = pyotp.TOTP(secret).provisioning_uri(name=args.identifiant, issuer_name="qualitos.fr admin")

    print("\nEnregistrez ce compte dans votre application d'authentification, puis effacez l'écran :\n")
    print(uri)
    montre_qr(uri)

    if not args.creer:
        print("\nAucun secret créé (option --creer absente).")
        return 0
    input("\nCompte enregistré dans l'application ? Entrée pour créer le secret, Ctrl+C pour annuler. ")
    resultat = subprocess.run(["kubectl", "apply", "-f", "-"], input=manifeste(args.identifiant, hache, secret),
                              text=True, check=False)
    if resultat.returncode == 0:
        print("Secret site-admin à jour. Redémarrez le service : "
              "kubectl -n qualitos-site rollout restart deployment/site-contact")
    return resultat.returncode


if __name__ == "__main__":
    sys.exit(main())
