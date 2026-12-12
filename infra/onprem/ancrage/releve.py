#!/usr/bin/env python3
"""Relevé d'ancrage d'une installation sur site (ADR 0161).

    releve.py construire --client <uuid> --recus <tsv> --evenements <tsv> --sortie <json>
    releve.py verifier   <releve.json> --empreinte <hex> [--empreinte <hex>…] [--temoin <json>]
    releve.py sceller    <releve.json> --empreinte <hex> --passerelle <url> --sortie <json>

Le serveur du client signe et chaîne ses reçus d'ancrage (ADR 0012, phase A).
Le RELEVÉ en est la copie portable : pour chaque reçu, sa racine de Merkle, son
chaînage et sa signature hybride ; pour chaque événement d'audit, son empreinte
et le reçu qui l'ancre. Des empreintes seulement — aucune donnée de l'audit,
aucune donnée personnelle (CLAUDE.md §11.3).

  construire  assemble le relevé depuis les deux extractions de la base
              (qualitos-compose.sh ancrage / install.sh ancrage le font).
  verifier    ce qu'un auditeur exécute HORS du serveur : il recalcule chaque
              racine de Merkle, le chaînage des événements et des reçus, et
              vérifie chaque signature (Ed25519 et ML-DSA-65) avec OpenSSL,
              contre l'empreinte de clé remise hors du serveur. Avec --temoin,
              il confronte le sceau du relevé à celui inscrit au consortium.
  sceller     côté éditeur : vérifie le relevé, puis inscrit son SCEAU au
              consortium Hyperledger Fabric par la passerelle d'ancrage
              (blockchain-service), et écrit le témoin de l'inscription.

Le SCEAU résume tout le relevé : le dernier reçu enchaîne tous les précédents,
qui enchaînent eux-mêmes les racines des lots d'événements. Inscrire ce seul
hash au consortium date et fige l'ensemble.

Sans dépendance : bibliothèque standard de Python, et le binaire `openssl`
(3.0 pour Ed25519, 3.5 pour ML-DSA-65 ; QOS_OPENSSL pour en désigner un autre).
Codes de sortie : 0 vérifié, 1 altération ou refus, 2 usage ou fichier illisible.
"""
import argparse
import base64
import hashlib
import io
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timezone

FORMAT = "qualitos-releve-ancrage/1"
FORMAT_TEMOIN = "qualitos-temoin-ancrage/1"
GENESE = "0" * 64
HEX64 = re.compile(r"^[0-9a-f]{64}$")
UUID_RE = re.compile(r"^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
# Noms OpenSSL des algorithmes de l'enveloppe (SignatureAlgorithm côté Java).
OPENSSL_ALGO = {"ED25519": "ED25519", "ML_DSA_65": "ML-DSA-65"}


class Illisible(Exception):
    """Fichier ou argument inexploitable : code 2."""


def sha256_hex(texte):
    return hashlib.sha256(texte.encode("utf-8")).hexdigest()


# --------------------------------------------------------------- Merkle ----
def racine_merkle(feuilles):
    """Même convention que MerkleTree (moteur) : chaque feuille est hachée sous
    sa forme hexadécimale, un niveau impair duplique son dernier nœud, et l'on
    hache la CONCATÉNATION DES CHAÎNES hexadécimales."""
    if not feuilles:
        raise ValueError("au moins une feuille")
    niveau = [sha256_hex(f) for f in feuilles]
    while len(niveau) > 1:
        suivant = []
        for i in range(0, len(niveau), 2):
            gauche = niveau[i]
            droite = niveau[i + 1] if i + 1 < len(niveau) else gauche
            suivant.append(sha256_hex(gauche + droite))
        niveau = suivant
    return niveau[0]


def empreinte_recu(racine, precedent, signe_le_ms, seq):
    """receipt_hash du moteur (SignedAnchorAdapter)."""
    return sha256_hex("%s|%s|%d|%d" % (racine, precedent, signe_le_ms, seq))


# ------------------------------------------------------------ enveloppe ----
def _lire_utf(flux):
    (n,) = struct.unpack(">H", flux.read(2))
    return flux.read(n).decode("utf-8")


def lire_enveloppe(encodee):
    """SignatureEnvelope.decode (bibliothèque crypto) : Base64URL sans bourrage
    d'un flux DataOutputStream — version, suite, keyRef, signedAt, parties."""
    brut = base64.urlsafe_b64decode(encodee + "=" * (-len(encodee) % 4))
    flux = io.BytesIO(brut)
    version = flux.read(1)[0]
    suite = _lire_utf(flux)
    cle = _lire_utf(flux)
    flux.read(8)
    parties = []
    for _ in range(flux.read(1)[0]):
        algo = _lire_utf(flux)
        (n,) = struct.unpack(">i", flux.read(4))
        publique = flux.read(n)
        (n,) = struct.unpack(">i", flux.read(4))
        signature = flux.read(n)
        if len(publique) == 0 or len(signature) == 0:
            raise ValueError("partie vide")
        parties.append((algo, publique, signature))
    if flux.read(1):
        raise ValueError("octets en trop")
    return {"version": version, "suite": suite, "cle": cle, "parties": parties}


def empreinte_cle(parties):
    """Empreinte de la clé de plateforme : SHA-256 des clés publiques (SPKI) de
    toutes les parties, rangées par algorithme. C'est la valeur à remettre à
    l'auditeur HORS du serveur — elle épingle la clé qui a signé."""
    lignes = "".join("%s:%s\n" % (a, p.hex()) for a, p, _ in sorted(parties, key=lambda x: x[0]))
    return sha256_hex(lignes)


def sceau(client, seq, empreinte_sommet, empreintes_cles):
    return sha256_hex("%s\n%s\n%d\n%s\n%s\n" % (
        FORMAT, client, seq, empreinte_sommet, ",".join(sorted(empreintes_cles))))


# --------------------------------------------------------------- OpenSSL ----
class OpenSSL:
    def __init__(self):
        self.binaire = os.environ.get("QOS_OPENSSL") or shutil.which("openssl")
        self.dossier = tempfile.mkdtemp(prefix="releve-")
        self.cles = {}
        self.algos = None

    def fermer(self):
        shutil.rmtree(self.dossier, ignore_errors=True)

    def sait(self, algo):
        if not self.binaire:
            return False
        if self.algos is None:
            try:
                sortie = subprocess.run([self.binaire, "list", "-signature-algorithms"],
                                        capture_output=True, text=True, check=False).stdout
            except OSError:
                sortie = ""
            self.algos = sortie.upper()
        nom = OPENSSL_ALGO.get(algo)
        return bool(nom) and nom in self.algos

    def _fichier(self, nom, contenu):
        chemin = os.path.join(self.dossier, nom)
        with open(chemin, "wb") as f:
            f.write(contenu)
        return chemin

    def verifie(self, publique, message, signature):
        if publique not in self.cles:
            pem = ("-----BEGIN PUBLIC KEY-----\n%s\n-----END PUBLIC KEY-----\n" % "\n".join(
                re.findall(".{1,64}", base64.b64encode(publique).decode()))).encode()
            self.cles[publique] = self._fichier("cle-%d.pem" % len(self.cles), pem)
        msg = self._fichier("message.bin", message)
        sig = self._fichier("signature.bin", signature)
        r = subprocess.run([self.binaire, "pkeyutl", "-verify", "-pubin", "-inkey", self.cles[publique],
                            "-rawin", "-in", msg, "-sigfile", sig], capture_output=True, check=False)
        return r.returncode == 0


# ------------------------------------------------------------ construire ----
def lire_tsv(chemin, colonnes):
    lignes = []
    with io.open(chemin, encoding="utf-8") as f:
        for n, ligne in enumerate(f, 1):
            ligne = ligne.rstrip("\r\n")
            if not ligne:
                continue
            champs = ligne.split("\t")
            if len(champs) != colonnes:
                raise Illisible("%s, ligne %d : %d colonnes au lieu de %d" % (chemin, n, len(champs), colonnes))
            lignes.append(champs)
    return lignes


def construire(args):
    if not UUID_RE.match(args.client):
        raise Illisible("client invalide : %s" % args.client)
    recus = [{"id": c[0], "seq": int(c[1]), "racine": c[2], "precedent": c[3], "empreinte": c[4],
              "signature": c[5], "signe_le_ms": int(c[6])} for c in lire_tsv(args.recus, 7)]
    evenements = [{"seq": int(c[0]), "empreinte": c[1].strip(), "precedente": c[2].strip(), "recu": c[3]}
                  for c in lire_tsv(args.evenements, 4)]
    recus.sort(key=lambda r: r["seq"])
    evenements.sort(key=lambda e: e["seq"])
    try:
        cles = sorted({empreinte_cle(lire_enveloppe(r["signature"])["parties"]) for r in recus})
    except (ValueError, IndexError, struct.error) as e:
        raise Illisible("signature de reçu illisible : %s" % e)
    releve = {
        "format": FORMAT,
        "client": args.client,
        "etabli_le": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "empreintes_cles": cles,
        "sceau": sceau(args.client, recus[-1]["seq"], recus[-1]["empreinte"], cles) if recus else None,
        "recus": recus,
        "evenements": evenements,
    }
    with io.open(args.sortie, "w", encoding="utf-8") as f:
        json.dump(releve, f, ensure_ascii=False, indent=1)
        f.write("\n")
    ancres = sum(1 for e in evenements if e["recu"])
    print("Relevé d'ancrage : %s" % args.sortie)
    print("  client                 %s" % args.client)
    print("  reçus signés           %d" % len(recus))
    print("  événements ancrés      %d" % ancres)
    print("  en attente du lot      %d" % (len(evenements) - ancres))
    for c in cles:
        print("  empreinte de clé       %s" % c)
    print("  sceau                  %s" % (releve["sceau"] or "(aucun reçu : rien à sceller)"))
    return 0


# -------------------------------------------------------------- vérifier ----
def charger(chemin):
    try:
        with io.open(chemin, encoding="utf-8") as f:
            releve = json.load(f)
    except (OSError, ValueError) as e:
        raise Illisible("relevé illisible : %s" % e)
    if not isinstance(releve, dict) or releve.get("format") != FORMAT:
        raise Illisible("ce fichier n'est pas un relevé %s" % FORMAT)
    return releve


class Constat:
    def __init__(self):
        self.erreurs = []
        self.avertissements = []

    def ko(self, msg):
        self.erreurs.append(msg)

    def attention(self, msg):
        self.avertissements.append(msg)


def examiner(releve, empreintes_epinglees, openssl):
    """Tout ce qui se recalcule. Rend (constat, compte rendu)."""
    if releve.get("recus") and not openssl.sait("ED25519"):
        # Ne rien conclure plutôt que conclure à tort : ce n'est pas le relevé
        # qui est en cause, c'est le poste qui ne sait pas vérifier.
        raise Illisible("OpenSSL 3 (ou QOS_OPENSSL) requis pour vérifier les signatures Ed25519 : "
                        "rien n'a été conclu.")
    c = Constat()
    rapport = {"signatures": 0, "ml_dsa_non_verifiee": 0}
    client = releve.get("client", "")
    recus = releve.get("recus") or []
    evenements = releve.get("evenements") or []
    if not UUID_RE.match(str(client)):
        c.ko("client invalide : %r" % client)

    # 1. Chaînage des événements d'audit : séquence continue, chaque empreinte
    #    reprise par la suivante. Une suppression ou une insertion se voit ici.
    attendu, precedente = 1, ""
    for e in evenements:
        if not HEX64.match(e.get("empreinte", "")):
            c.ko("événement %s : empreinte mal formée" % e.get("seq"))
        if e.get("seq") != attendu:
            c.ko("événements : séquence %s au lieu de %d (événement manquant ou ajouté)" % (e.get("seq"), attendu))
            attendu = e.get("seq", attendu)
        if e.get("precedente", "") != precedente:
            c.ko("événement %s : ne reprend pas l'empreinte de l'événement précédent" % e.get("seq"))
        precedente = e.get("empreinte", "")
        attendu += 1

    # 2. Chaînage des reçus : chacun reprend l'empreinte du précédent, et son
    #    empreinte se recalcule depuis sa racine, sa date et son rang.
    precedent = GENESE
    for i, r in enumerate(recus, 1):
        if r.get("seq") != i:
            c.ko("reçus : rang %s au lieu de %d (reçu manquant ou ajouté)" % (r.get("seq"), i))
        if r.get("precedent") != precedent:
            c.ko("reçu %s : ne reprend pas l'empreinte du reçu précédent" % r.get("seq"))
        if not (HEX64.match(str(r.get("racine", ""))) and isinstance(r.get("signe_le_ms"), int)):
            c.ko("reçu %s : champs mal formés" % r.get("seq"))
        elif empreinte_recu(r["racine"], r.get("precedent", ""), r["signe_le_ms"], r.get("seq", 0)) != r.get("empreinte"):
            c.ko("reçu %s : son empreinte ne se recalcule pas (racine, date ou rang modifiés)" % r.get("seq"))
        precedent = r.get("empreinte", "")

    # 3. Chaque lot : la racine de Merkle recalculée depuis les empreintes des
    #    événements qu'il ancre doit être celle que le reçu a signée.
    par_recu = {}
    for e in evenements:
        if e.get("recu"):
            par_recu.setdefault(e["recu"], []).append(e)
    ids = {r.get("id") for r in recus}
    for ref in sorted(set(par_recu) - ids):
        c.ko("%d événement(s) ancré(s) sous « %s », qui n'est aucun reçu du relevé" % (len(par_recu[ref]), ref))
    fin_precedente = 0
    for r in recus:
        lot = sorted(par_recu.get(r.get("id"), []), key=lambda e: e["seq"])
        if not lot:
            c.ko("reçu %s : aucun événement ne lui est rattaché" % r.get("seq"))
            continue
        if HEX64.match(str(r.get("racine", ""))) and racine_merkle([e["empreinte"] for e in lot]) != r["racine"]:
            c.ko("reçu %s : la racine de Merkle de son lot ne se recalcule pas (événement modifié, retiré ou ajouté)"
                 % r.get("seq"))
        if lot[0]["seq"] <= fin_precedente:
            c.attention("reçu %s : son lot chevauche le précédent" % r.get("seq"))
        fin_precedente = max(fin_precedente, lot[-1]["seq"])
    if recus:
        tardifs = [e["seq"] for e in evenements if not e.get("recu") and e["seq"] < fin_precedente]
        if tardifs:
            c.attention("%d événement(s) non ancré(s) avant le dernier lot (premier : %d)" % (len(tardifs), tardifs[0]))

    # 4. Signatures : chaque partie de l'enveloppe, sur la racine signée, et la
    #    clé épinglée par l'empreinte remise hors du serveur.
    cles_vues = set()
    for r in recus:
        try:
            env = lire_enveloppe(r.get("signature", ""))
        except (ValueError, IndexError, struct.error, TypeError) as ex:
            c.ko("reçu %s : signature illisible (%s)" % (r.get("seq"), ex))
            continue
        empreinte = empreinte_cle(env["parties"])
        cles_vues.add(empreinte)
        if empreinte not in empreintes_epinglees:
            c.ko("reçu %s : signé par une clé que l'empreinte remise n'épingle pas (%s)" % (r.get("seq"), empreinte))
        message = str(r.get("racine", "")).encode("utf-8")
        algos = {a for a, _, _ in env["parties"]}
        if "ED25519" not in algos:
            c.ko("reçu %s : pas de signature Ed25519" % r.get("seq"))
        for algo, publique, signature in env["parties"]:
            if not openssl.sait(algo):
                rapport["ml_dsa_non_verifiee"] += 1
                continue
            if openssl.verifie(publique, message, signature):
                rapport["signatures"] += 1
            else:
                c.ko("reçu %s : signature %s INVALIDE" % (r.get("seq"), algo))

    # 5. Le résumé porté par le fichier doit être celui qui se recalcule.
    cles = sorted(cles_vues)
    attendu_sceau = sceau(client, recus[-1].get("seq", 0), recus[-1].get("empreinte", ""), cles) if recus else None
    if releve.get("empreintes_cles") != cles:
        c.ko("les empreintes de clés annoncées ne sont pas celles des signatures")
    if releve.get("sceau") != attendu_sceau:
        c.ko("le sceau annoncé ne se recalcule pas")
    rapport.update(recus=len(recus), evenements=len(evenements),
                   ancres=sum(1 for e in evenements if e.get("recu")), sceau=attendu_sceau, cles=cles)
    return c, rapport


def confronter_temoin(chemin, releve, rapport, c):
    try:
        with io.open(chemin, encoding="utf-8") as f:
            t = json.load(f)
    except (OSError, ValueError) as e:
        raise Illisible("témoin illisible : %s" % e)
    if not isinstance(t, dict) or t.get("format") != FORMAT_TEMOIN:
        raise Illisible("ce fichier n'est pas un témoin %s" % FORMAT_TEMOIN)
    if t.get("client") != releve.get("client") or t.get("sceau") != rapport["sceau"]:
        c.ko("le témoin porte sur un autre client ou un autre sceau")
    confronter_dict(t, releve, rapport, c)
    return t


def verifier(args):
    releve = charger(args.releve)
    for e in args.empreinte:
        if not HEX64.match(e):
            raise Illisible("empreinte de clé mal formée : %s" % e)
    openssl = OpenSSL()
    try:
        c, rapport = examiner(releve, set(args.empreinte), openssl)
    finally:
        openssl.fermer()
    temoin = confronter_temoin(args.temoin, releve, rapport, c) if args.temoin else None

    print("Relevé d'ancrage %s — client %s" % (args.releve, releve.get("client")))
    print("  %d reçu(s), %d événement(s) dont %d ancré(s)" % (rapport["recus"], rapport["evenements"], rapport["ancres"]))
    print("  %d signature(s) vérifiée(s) par OpenSSL" % rapport["signatures"])
    if rapport["ml_dsa_non_verifiee"]:
        print("  ! %d signature(s) ML-DSA-65 NON vérifiée(s) : l'OpenSSL de ce poste ne connaît pas"
              " ML-DSA (3.5 requis). Ed25519 seule a été vérifiée." % rapport["ml_dsa_non_verifiee"])
    print("  sceau %s" % (rapport["sceau"] or "(aucun reçu)"))
    if temoin and not c.erreurs:
        inscrit = temoin.get("enregistrement") or {}
        print("  sceau inscrit au consortium : transaction %s, le %s"
              % (temoin.get("transaction"), inscrit.get("anchoredAt", "?")))
    for a in c.avertissements:
        print("  ! %s" % a)
    for e in c.erreurs:
        print("  ✗ %s" % e)
    if c.erreurs:
        print("NON VÉRIFIÉ : %d anomalie(s)." % len(c.erreurs))
        return 1
    print("VÉRIFIÉ.")
    return 0


# --------------------------------------------------------------- sceller ----
def sceller(args):
    releve = charger(args.releve)
    openssl = OpenSSL()
    try:
        c, rapport = examiner(releve, set(args.empreinte), openssl)
    finally:
        openssl.fermer()
    if c.erreurs:
        for e in c.erreurs:
            print("  ✗ %s" % e, file=sys.stderr)
        print("Relevé refusé : rien n'est inscrit au consortium.", file=sys.stderr)
        return 1
    if not rapport["sceau"]:
        print("Relevé sans reçu : rien à sceller.", file=sys.stderr)
        return 1
    url = urllib.parse.urlparse(args.passerelle)
    if url.scheme not in ("http", "https") or not url.netloc:
        raise Illisible("adresse de passerelle invalide : %s" % args.passerelle)
    corps = json.dumps({"tenantId": releve["client"], "merkleRoot": rapport["sceau"],
                        "timestamp": releve.get("etabli_le"), "eventCount": rapport["ancres"]}).encode()
    requete = urllib.request.Request(args.passerelle.rstrip("/") + "/internal/v1/anchor", data=corps,
                                     headers={"Content-Type": "application/json"}, method="POST")
    try:
        with urllib.request.urlopen(requete, timeout=60) as rep:  # nosec B310 : schéma contrôlé ci-dessus
            reponse = json.loads(rep.read().decode("utf-8"))
    except (urllib.error.URLError, OSError, ValueError) as e:
        print("Passerelle d'ancrage injoignable ou réponse illisible : %s" % e, file=sys.stderr)
        return 1
    try:
        inscrit = json.loads(reponse.get("record") or "{}")
    except ValueError:
        inscrit = {}
    temoin = {"format": FORMAT_TEMOIN, "client": releve["client"], "sceau": rapport["sceau"],
              "transaction": reponse.get("txId"), "enregistrement": inscrit}
    c2 = Constat()
    confronter_dict(temoin, releve, rapport, c2)
    if c2.erreurs:
        for e in c2.erreurs:
            print("  ✗ %s" % e, file=sys.stderr)
        print("La passerelle a répondu un enregistrement qui ne correspond pas au relevé.", file=sys.stderr)
        return 1
    with io.open(args.sortie, "w", encoding="utf-8") as f:
        json.dump(temoin, f, ensure_ascii=False, indent=1)
        f.write("\n")
    print("Sceau %s inscrit au consortium : transaction %s." % (rapport["sceau"], temoin["transaction"]))
    print("Témoin : %s" % args.sortie)
    return 0


def confronter_dict(t, releve, rapport, c):
    inscrit = t.get("enregistrement") or {}
    if inscrit.get("tenantId") != releve.get("client"):
        c.ko("le témoin porte sur un autre client")
    if inscrit.get("merkleRoot") != rapport["sceau"]:
        c.ko("le sceau inscrit au consortium n'est pas celui de ce relevé")
    if not t.get("transaction") or inscrit.get("txId") != t.get("transaction"):
        c.ko("le témoin ne nomme pas de transaction cohérente")


# ------------------------------------------------------------------ main ----
def main(argv):
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
        sys.stderr.reconfigure(encoding="utf-8")
    p = argparse.ArgumentParser(prog="releve.py", description=__doc__.split("\n")[0])
    sub = p.add_subparsers(dest="commande", required=True)
    b = sub.add_parser("construire")
    b.add_argument("--client", required=True)
    b.add_argument("--recus", required=True)
    b.add_argument("--evenements", required=True)
    b.add_argument("--sortie", required=True)
    v = sub.add_parser("verifier")
    v.add_argument("releve")
    v.add_argument("--empreinte", action="append", required=True)
    v.add_argument("--temoin")
    s = sub.add_parser("sceller")
    s.add_argument("releve")
    s.add_argument("--empreinte", action="append", required=True)
    s.add_argument("--passerelle", required=True)
    s.add_argument("--sortie", required=True)
    args = p.parse_args(argv)
    try:
        return {"construire": construire, "verifier": verifier, "sceller": sceller}[args.commande](args)
    except Illisible as e:
        print(str(e), file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
