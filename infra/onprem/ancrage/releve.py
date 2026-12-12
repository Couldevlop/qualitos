#!/usr/bin/env python3
"""Relevé d'ancrage d'une installation sur site (ADR 0161).

    releve.py construire --client <uuid> --recus <tsv> --evenements <tsv> --sortie <json>
    releve.py verifier   <releve.json> --client <uuid> --empreinte <hex> [--empreinte <hex>…]
                         [--rang-minimal <n>] [--passerelle <url>]
    releve.py sceller    <releve.json> --client <uuid> --empreinte <hex> --passerelle <url> --sortie <json>

Le serveur du client signe et chaîne ses reçus d'ancrage (ADR 0012, phase A).
Chaque signature porte sur le CLIENT et l'EMPREINTE CHAÎNÉE du reçu (racine,
reçu précédent, date, rang) : ni le chaînage ni le client ne se réécrivent sans
la clé. Le RELEVÉ en est la copie portable : pour chaque reçu, sa racine de
Merkle, son chaînage et sa signature hybride ; pour chaque événement d'audit,
son empreinte et le reçu qui l'ancre. Des empreintes seulement — aucune donnée
de l'audit, aucune donnée personnelle (CLAUDE.md §11.3).

  construire  assemble le relevé depuis les deux extractions de la base
              (qualitos-compose.sh ancrage / install.sh ancrage le font).
  verifier    ce qu'un auditeur exécute HORS du serveur. Le client (licence) et
              l'empreinte de clé (procès-verbal d'installation) viennent de lui,
              jamais du relevé. Il recalcule chaque racine de Merkle, le
              chaînage des événements et des reçus, vérifie chaque signature
              (Ed25519 et ML-DSA-65) avec OpenSSL ; --rang-minimal refuse un
              relevé plus court qu'un relevé déjà vu ; --passerelle interroge
              le REGISTRE pour dire si le sceau y est inscrit.
  sceller     côté éditeur : vérifie le relevé, puis inscrit son SCEAU au
              consortium Hyperledger Fabric par la passerelle d'ancrage
              (blockchain-service), et écrit une trace de l'opération.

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
FORMAT_RECU = "qualitos-recu-ancrage/2"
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


def message_signe(client, empreinte):
    """Ce que signe le moteur (AnchorReceiptSeal.signedMessage) : le client et
    l'empreinte chaînée du reçu — jamais la seule racine (ADR 0161)."""
    return ("%s|%s|%s" % (FORMAT_RECU, client, empreinte)).encode("utf-8")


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


def examiner(releve, client_attendu, empreintes_epinglees, openssl, rang_minimal=0):
    """Tout ce qui se recalcule. Rend (constat, compte rendu).

    Le client attendu et l'empreinte de clé viennent de l'auditeur (licence du
    client, procès-verbal d'installation), jamais du relevé : un relevé ne se
    certifie pas lui-même."""
    if not openssl.sait("ED25519"):
        # Ne rien conclure plutôt que conclure à tort : ce n'est pas le relevé
        # qui est en cause, c'est le poste qui ne sait pas vérifier.
        raise Illisible("OpenSSL 3 (ou QOS_OPENSSL) requis pour vérifier les signatures Ed25519 : "
                        "rien n'a été conclu.")
    c = Constat()
    rapport = {"signatures": 0, "ml_dsa_non_verifiee": 0}
    client = releve.get("client", "")
    recus = releve.get("recus") or []
    evenements = releve.get("evenements") or []
    if client != client_attendu:
        c.ko("le relevé porte sur le client %r, pas sur %s" % (client, client_attendu))
    if not recus:
        c.ko("aucun reçu : rien n'est ancré, rien ne peut être vérifié")
    elif recus[-1].get("seq", 0) < rang_minimal:
        c.ko("dernier reçu au rang %s, en deçà du rang %d déjà connu : relevé tronqué ou ancien"
             % (recus[-1].get("seq"), rang_minimal))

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

    # 4. Signatures : chaque partie de l'enveloppe porte sur le CLIENT ET
    #    L'EMPREINTE CHAÎNÉE du reçu (racine, précédent, date, rang) — réécrire
    #    le chaînage ou changer de client l'invalide. Clé épinglée par
    #    l'empreinte remise hors du serveur.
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
        message = message_signe(client_attendu, str(r.get("empreinte", "")))
        algos = {a for a, _, _ in env["parties"]}
        if "ED25519" not in algos:
            c.ko("reçu %s : pas de signature Ed25519" % r.get("seq"))
        for algo, publique, signature in env["parties"]:
            if not openssl.sait(algo):
                rapport["ml_dsa_non_verifiee"] += 1
                continue
            if openssl.verifie(publique, message, signature):
                rapport["signatures"] += 1
            elif openssl.verifie(publique, str(r.get("racine", "")).encode("utf-8"), signature):
                c.ko("reçu %s : signé selon l'ancien format (racine seule) — son chaînage et son client"
                     " ne sont pas couverts par la signature" % r.get("seq"))
            else:
                c.ko("reçu %s : signature %s INVALIDE" % (r.get("seq"), algo))
    for e in sorted(set(empreintes_epinglees) - cles_vues):
        c.ko("l'empreinte de clé remise %s n'a signé aucun reçu de ce relevé" % e)

    # 5. Le résumé porté par le fichier doit être celui qui se recalcule.
    cles = sorted(cles_vues)
    attendu_sceau = sceau(client_attendu, recus[-1].get("seq", 0), recus[-1].get("empreinte", ""), cles) if recus else None
    if releve.get("empreintes_cles") != cles:
        c.ko("les empreintes de clés annoncées ne sont pas celles des signatures")
    if releve.get("sceau") != attendu_sceau:
        c.ko("le sceau annoncé ne se recalcule pas")
    rapport.update(recus=len(recus), evenements=len(evenements),
                   ancres=sum(1 for e in evenements if e.get("recu")), sceau=attendu_sceau, cles=cles)
    return c, rapport


def adresse(passerelle):
    url = urllib.parse.urlparse(passerelle)
    if url.scheme not in ("http", "https") or not url.netloc:
        raise Illisible("adresse de passerelle invalide : %s" % passerelle)
    return passerelle.rstrip("/")


def consulter_registre(passerelle, client, sceau_attendu, c):
    """Interroge le REGISTRE (VerifyEvidence par la passerelle) : seule une
    réponse du registre autorise à dire que le sceau y est inscrit. Un fichier
    local n'en est jamais la preuve."""
    requete = "%s/internal/v1/verify?%s" % (adresse(passerelle), urllib.parse.urlencode(
        {"tenantId": client, "root": sceau_attendu}))
    try:
        with urllib.request.urlopen(requete, timeout=60) as rep:  # nosec B310 : schéma contrôlé
            inscrit = json.loads(json.loads(rep.read().decode("utf-8")).get("record") or "{}")
    except urllib.error.HTTPError as e:
        c.ko("le registre ne connaît pas ce sceau pour ce client (réponse %d)" % e.code)
        return None
    except (urllib.error.URLError, OSError, ValueError, AttributeError) as e:
        c.ko("registre injoignable ou réponse illisible : %s" % e)
        return None
    if inscrit.get("tenantId") != client or inscrit.get("merkleRoot") != sceau_attendu or not inscrit.get("txId"):
        c.ko("le registre répond un enregistrement qui n'est pas ce sceau pour ce client")
        return None
    return inscrit


def epingles(args):
    if not UUID_RE.match(args.client):
        raise Illisible("client invalide : %s" % args.client)
    for e in args.empreinte:
        if not HEX64.match(e):
            raise Illisible("empreinte de clé mal formée : %s" % e)
    return set(args.empreinte)


def verifier(args):
    releve = charger(args.releve)
    cles = epingles(args)
    openssl = OpenSSL()
    try:
        c, rapport = examiner(releve, args.client, cles, openssl, args.rang_minimal)
    finally:
        openssl.fermer()
    inscrit = None
    if args.passerelle and not c.erreurs:
        inscrit = consulter_registre(args.passerelle, args.client, rapport["sceau"], c)

    print("Relevé d'ancrage %s — client %s" % (args.releve, releve.get("client")))
    print("  %d reçu(s), %d événement(s) dont %d ancré(s)" % (rapport["recus"], rapport["evenements"], rapport["ancres"]))
    print("  %d signature(s) vérifiée(s) par OpenSSL" % rapport["signatures"])
    if rapport["ml_dsa_non_verifiee"]:
        print("  ! %d signature(s) ML-DSA-65 NON vérifiée(s) : l'OpenSSL de ce poste ne connaît pas"
              " ML-DSA (3.5 requis). Ed25519 seule a été vérifiée." % rapport["ml_dsa_non_verifiee"])
    print("  sceau %s" % (rapport["sceau"] or "(aucun reçu)"))
    if inscrit:
        print("  registre interrogé : sceau inscrit, transaction %s, le %s"
              % (inscrit.get("txId"), inscrit.get("anchoredAt", "?")))
    elif not args.passerelle:
        print("  registre non interrogé (--passerelle) : l'inscription au consortium n'est pas vérifiée")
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
    cles = epingles(args)
    base = adresse(args.passerelle)
    openssl = OpenSSL()
    try:
        c, rapport = examiner(releve, args.client, cles, openssl)
    finally:
        openssl.fermer()
    if c.erreurs:
        for e in c.erreurs:
            print("  ✗ %s" % e, file=sys.stderr)
        print("Relevé refusé : rien n'est inscrit au consortium.", file=sys.stderr)
        return 1
    corps = json.dumps({"tenantId": args.client, "merkleRoot": rapport["sceau"],
                        "timestamp": releve.get("etabli_le"), "eventCount": rapport["ancres"]}).encode()
    requete = urllib.request.Request(base + "/internal/v1/anchor", data=corps,
                                     headers={"Content-Type": "application/json"}, method="POST")
    try:
        with urllib.request.urlopen(requete, timeout=60) as rep:  # nosec B310 : schéma contrôlé
            reponse = json.loads(rep.read().decode("utf-8"))
        inscrit = json.loads(reponse.get("record") or "{}")
    except (urllib.error.URLError, OSError, ValueError, AttributeError) as e:
        print("Passerelle d'ancrage injoignable ou réponse illisible : %s" % e, file=sys.stderr)
        return 1
    if (inscrit.get("tenantId") != args.client or inscrit.get("merkleRoot") != rapport["sceau"]
            or not reponse.get("txId") or inscrit.get("txId") != reponse.get("txId")):
        print("La passerelle a répondu un enregistrement qui ne correspond pas au relevé.", file=sys.stderr)
        return 1
    # Le témoin est une TRACE de l'opération, pas une preuve : l'auditeur
    # interroge le registre (verifier --passerelle), il ne croit pas ce fichier.
    temoin = {"format": FORMAT_TEMOIN, "client": args.client, "sceau": rapport["sceau"],
              "transaction": reponse.get("txId"), "enregistrement": inscrit}
    with io.open(args.sortie, "w", encoding="utf-8") as f:
        json.dump(temoin, f, ensure_ascii=False, indent=1)
        f.write("\n")
    print("Sceau %s inscrit au consortium : transaction %s." % (rapport["sceau"], temoin["transaction"]))
    print("Trace de l'opération : %s" % args.sortie)
    return 0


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
    v.add_argument("--client", required=True)
    v.add_argument("--empreinte", action="append", required=True)
    v.add_argument("--rang-minimal", dest="rang_minimal", type=int, default=0)
    v.add_argument("--passerelle")
    s = sub.add_parser("sceller")
    s.add_argument("releve")
    s.add_argument("--client", required=True)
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
