"""Prépare le compte d'administration du site : empreinte Argon2id et secret TOTP.

À lancer par le titulaire du compte, sur son poste ou sur le nœud, jamais en CI :

    python -m pip install argon2-cffi pyotp        # qrcode, facultatif, pour un QR à l'écran
    python apps/site-contact/outils/compte_admin.py --identifiant <identifiant> --creer

Deux comptes existent : `admin` (secret `site-admin`, par défaut) et `redaction`
(secret `site-redaction`, option --role redaction). Chacun est créé par son titulaire.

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

# Pour chaque compte : le nom du secret Kubernetes et le préfixe de ses variables.
COMPTES = {
    "admin": ("site-admin", "SITE_ADMIN"),
    "redaction": ("site-redaction", "SITE_REDACTION"),
}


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


def manifeste(role: str, identifiant: str, hache: str, secret: str) -> str:
    nom, prefixe = COMPTES[role]

    def b64(texte: str) -> str:
        return base64.b64encode(texte.encode("utf-8")).decode("ascii")

    return (
        f"apiVersion: v1\nkind: Secret\nmetadata:\n  name: {nom}\n  namespace: qualitos-site\n"
        "type: Opaque\ndata:\n"
        f"  {prefixe}_IDENTIFIANT: {b64(identifiant)}\n"
        f"  {prefixe}_HACHE: {b64(hache)}\n"
        f"  {prefixe}_TOTP: {b64(secret)}\n"
    )


def parseur() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    p.add_argument("--identifiant", required=True)
    p.add_argument("--role", choices=sorted(COMPTES), default="admin",
                   help="le compte à préparer : admin (défaut) ou redaction")
    p.add_argument("--creer", action="store_true",
                   help="crée ou remplace le secret du compte avec kubectl")
    return p


def main() -> int:
    from argon2 import PasswordHasher
    import pyotp

    args = parseur().parse_args()
    nom_secret = COMPTES[args.role][0]

    hache = PasswordHasher().hash(demande_mot_de_passe())
    secret = pyotp.random_base32(32)
    uri = pyotp.TOTP(secret).provisioning_uri(name=args.identifiant, issuer_name=f"qualitos.fr {args.role}")

    print("\nEnregistrez ce compte dans votre application d'authentification, puis effacez l'écran :\n")
    print(uri)
    montre_qr(uri)

    if not args.creer:
        print("\nAucun secret créé (option --creer absente).")
        return 0
    input("\nCompte enregistré dans l'application ? Entrée pour créer le secret, Ctrl+C pour annuler. ")
    resultat = subprocess.run(["kubectl", "apply", "-f", "-"], input=manifeste(args.role, args.identifiant, hache, secret),
                              text=True, check=False)
    if resultat.returncode == 0:
        print(f"Secret {nom_secret} à jour. Redémarrez le service : "
              "kubectl -n qualitos-site rollout restart deployment/site-contact")
    return resultat.returncode


if __name__ == "__main__":
    sys.exit(main())
