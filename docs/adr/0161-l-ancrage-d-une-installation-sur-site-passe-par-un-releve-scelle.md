# ADR 0161 — L'ancrage d'une installation sur site passe par un relevé scellé

- **Statut** : Accepté
- **Date** : 2026-12-12
- **Owners** : @Couldevlop
- **Portée** : `infra/onprem/ancrage/releve.py` (nouveau), `infra/onprem/lib.sh`,
  `infra/onprem/install.sh`, `infra/onprem/compose/*`, `infra/k8s/deploy.sh`,
  `infra/k8s/deps/55-cles-ancrage.yaml` (nouveau), `infra/k8s/qualitos/values-onprem.yaml`,
  `infra/k8s/qualitos/templates/deployment.yaml`, `infra/onprem/tests/*`
- **S'inscrit dans** : ADR 0011 (signature hybride), 0012 (ancrage, phases A et B),
  0082 à 0085 (édition sur site)
- **Numérotation** : 0158 et 0159 sont pris sur des branches ouvertes, 0160 est
  réservé à l'ADR de l'identité visuelle des cabinets partenaires écrit en
  parallèle : celui-ci prend 0161.

## Contexte

Décision des fondateurs du 2026-12-12 : l'ancrage blockchain est fourni aussi
pour une installation chez le client. Jusqu'ici, le dossier de livraison
annonçait le contraire, et `values-onprem.yaml` désactivait `blockchain-service`
« tant que le client n'exploite pas de réseau Fabric ».

Ce que montre le code au moment de décider :

1. **Une installation sur site ancre déjà, mais avec des clés jetables.** Le
   moteur tourne en profil `prod`. `SignedAnchorAdapter` et `AnchoringScheduler`
   (profil `!test`) y signent donc et chaînent un reçu par lot d'événements
   d'audit, toutes les cinq minutes (ADR 0012, phase A). Mais aucune
   installation ne renseigne `qualitos.crypto.key-dir`. `CryptoConfiguration`
   retombe alors sur `InMemorySigningKeyProvider`, et chaque démarrage du moteur
   tire des clés neuves. `HybridSignatureService.verify` épingle la clé : après
   un redémarrage, tous les reçus antérieurs répondent TAMPERED. L'ancrage existe,
   mais il ne survit pas à une mise à jour.
2. **Il n'y a pas de consortium à joindre.** `blockchain-service` est désactivé
   en préproduction comme en production (« réseau Fabric absent ») : aucune
   passerelle de l'éditeur n'est en service aujourd'hui.
3. **Le chemin `fabric` du moteur n'est pas sûr sur site.** Sous ce profil,
   `FabricBlockchainAnchorAdapter` stocke `fabric:<txId>` à la place de l'id du
   reçu. `AnchorVerificationService` ne trouve alors plus de reçu et répond
   NOT_ANCHORED. Quand Fabric est injoignable, il retombe sur un reçu signé et
   marque les événements ancrés pour de bon : ils ne repartent jamais vers le
   consortium. Ce n'est pas une file d'attente.
4. **Vérifier par `/api/v1/blockchain/verify`, c'est demander au serveur de se
   certifier lui-même.** Un auditeur ne peut pas s'en contenter.

## Options pesées

| | Air-gap | Poids sur le serveur du client | Vérifiable par un auditeur |
|---|---|---|---|
| **A. Ancrage sortant vers le consortium de l'éditeur** (mTLS, flux sortant seul) | impossible | faible | oui, par un tiers |
| **B. Nœud Fabric local dans le paquet** | possible | lourd : orderer, pair, CA, chaîne de construction du chaincode Go, plusieurs Go de mémoire | non : un réseau dont le client tient tous les nœuds ne le contredit pas plus que ses reçus signés |
| **C. Journal signé local + relevé exporté, scellé plus tard au consortium** | oui (le relevé voyage sur support amovible) | nul (rien à ajouter) | oui, hors du serveur, et par un tiers une fois le relevé scellé |

## Décision

**C, qui couvre aussi les sites connectés : un même chemin pour tous.**

### 1. Le journal local est la file d'attente, et ses clés deviennent durables

Les reçus signés et chaînés du moteur restent la première ligne (ADR 0012,
phase A). Ils sont produits hors ligne, sans un octet de plus à exploiter.
Pour qu'ils restent vérifiables :

- **mode léger** : volume `cles-ancrage` monté sur `/var/lib/qualitos/cles`
  (`QUALITOS_CRYPTO_KEY_DIR`). Un service d'initialisation le donne à l'UID
  65532 du moteur. La clé AES-256 qui chiffre les clés
  (`QUALITOS_CRYPTO_AES_KEY_BASE64`, 32 octets) est générée une fois dans `.env`
  et jamais régénérée. Le vidage quotidien emporte le dossier des clés,
  chiffré, dans `cles-ancrage.tar` ;
- **Kubernetes** : PVC `qualitos-cles-ancrage` (classe de stockage du site),
  monté par une nouvelle entrée `claimMounts` du chart. La clé AES est dans le
  secret `qualitos-api-quality-engine-crypto`, créé une fois par `deploy.sh
  onprem` et jamais régénéré.

Le SaaS n'est pas modifié ici (§18.2 #11). Il a le même défaut de clés jetables,
signalé dans « Conséquences ».

### 2. Le relevé d'ancrage : la copie portable du journal

`qualitos-compose.sh ancrage qualitos.conf` (mode léger) ou `install.sh ancrage
qualitos.conf` (Kubernetes) écrit `releve-ancrage-<date>.json`. Pour chaque
reçu, il contient sa racine de Merkle, son chaînage, sa date et son enveloppe de
signature. Pour chaque événement d'audit, il contient son rang, son empreinte,
l'empreinte qu'il reprend et le reçu qui l'ancre. **Des empreintes seulement**
(§11.3) : aucune colonne qui porte une donnée de l'audit n'est lue. Le client
vient de la licence et passe à `psql` en variable, jamais collé dans la requête.

Le relevé porte deux résumés, recalculables :

- **l'empreinte de clé** : SHA-256 des clés publiques (SPKI) de l'enveloppe,
  rangées par algorithme. C'est la valeur que le client remet à l'auditeur
  **hors du serveur** (procès-verbal d'installation, courrier) ;
- **le sceau** : SHA-256 du format, du client, du rang et de l'empreinte du
  dernier reçu, et des empreintes de clés. Le dernier reçu enchaîne tous les
  précédents, qui figent chacun la racine de leur lot : inscrire ce seul hash
  au consortium date et fige tout le journal.

### 3. Le sceau s'inscrit au consortium de l'éditeur

`releve.py sceller` tourne chez l'éditeur. Il **vérifie** d'abord le relevé : un
relevé altéré n'est jamais inscrit. Puis il appelle la passerelle existante
(`blockchain-service`, `POST /internal/v1/anchor`, chaincode `AnchorAudit(client,
sceau, date, n)`). Il refuse un enregistrement qui ne porte pas ce sceau et ce
client, puis écrit un **témoin** (transaction, enregistrement). Site isolé : le
relevé part sur support amovible, le témoin revient de même. Site connecté :
même fichier, envoyé. Le serveur du client n'ouvre aucun flux, ni entrant ni
sortant, et n'exécute aucun nœud Fabric.

L'envoi automatique depuis un site connecté (option A) n'est **pas** livré. Il
attendra un consortium en service, et une file de ré-ancrage dans le moteur
qu'aujourd'hui le chemin `fabric` n'est pas (contexte, point 3).

### 4. L'auditeur vérifie hors du serveur

`releve.py verifier <relevé> --empreinte <empreinte remise> [--temoin <témoin>]`
n'utilise que la bibliothèque standard de Python et le binaire `openssl`. Il
recalcule :

1. le chaînage des événements : rang continu, et chaque empreinte reprise par la
   suivante ;
2. le chaînage des reçus et leur empreinte : `sha256(racine|précédent|ms|rang)`,
   la formule de `SignedAnchorAdapter` ;
3. la racine de Merkle de chaque lot : convention de `MerkleTree`, feuilles
   hachées sous leur forme hexadécimale, dernier nœud dupliqué ;
4. chaque signature, Ed25519 (OpenSSL ≥ 3.0) et ML-DSA-65 (OpenSSL ≥ 3.5),
   contre la clé épinglée par l'empreinte remise ;
5. le sceau annoncé et, avec `--temoin`, sa concordance avec l'enregistrement
   du consortium.

Code 0 si tout est vérifié, 1 en cas d'altération, 2 si le poste ne sait pas
conclure. Sans OpenSSL 3, il ne conclut rien plutôt que de conclure à tort. Une
signature ML-DSA-65 que l'OpenSSL du poste ne sait pas lire est **dite** non
vérifiée, jamais tue.

## Justification

- **Air-gap** : seul C fonctionne sans aucun flux, et il ne demande rien de plus
  au serveur du client.
- **Poids d'exploitation** : B mettrait un réseau Fabric à opérer chez chaque
  client, pour un témoignage qui ne vaut rien puisque le client contrôle tous
  les nœuds.
- **Vérifiabilité** : la clé est épinglée hors du serveur, le relevé se
  recalcule sans lui faire confiance, et le sceau inscrit au consortium date le
  tout chez un tiers. Le premier sceau inscrit fige aussi l'empreinte de clé.
- **Sans duplication** : le relevé réutilise les reçus de la phase A et la
  passerelle de la phase B tels qu'ils existent. Aucune ligne du moteur ne
  change.

## Conséquences

- ✅ L'ancrage sur site survit aux redémarrages et aux mises à jour, et se
  vérifie sans faire confiance au serveur.
- ✅ Les signatures du moteur (BouncyCastle) sont prouvées lisibles par un
  OpenSSL tiers : le banc vérifie un jeu de reçus signé par
  `HybridSignatureService` lui-même, Ed25519 et ML-DSA-65.
- ⚠ **Non prouvé ici** : l'inscription sur un vrai réseau Hyperledger Fabric. Le
  banc simule la passerelle avec son contrat exact. Aucun consortium n'est en
  service, et le test E2E Fabric d'ADR 0012 reste à faire.
- ⚠ Les installations antérieures ont des reçus signés par des clés perdues. Le
  vérificateur les signale comme « signé par une clé que l'empreinte remise
  n'épingle pas ». Seuls les reçus signés depuis ce changement se vérifient.
- ⚠ **Kubernetes** : le PVC des clés n'est pas dans le vidage nocturne, qui ne
  prend que les bases. Il relève de la sauvegarde des volumes du site, avec le
  secret qui le chiffre.
- ⚠ **Signalé, non corrigé** (§18.2 #11) : la préproduction et la production
  SaaS n'ont pas non plus de `qualitos.crypto.key-dir`. Leurs reçus ne se
  vérifient plus après un redémarrage du moteur.
- ⚠ L'en-tête de `BlockchainAnchorPort` (« adapter stub »), la Phase B
  « en cours » d'ADR 0012 et l'index `docs/adr/README.md` (arrêté à 0138) ne
  sont pas mis à jour par ce lot.

## Tests d'invariant

`infra/onprem/tests/run-tests.sh`, section « relevé d'ancrage » et compléments :

- relevé intègre vérifié ; clé non épinglée, événement modifié, événement
  retiré, racine de reçu modifiée, reçu retiré, signatures permutées et sceau
  falsifié refusés, chacun avec la raison dite ;
- sans OpenSSL : code 2, rien de conclu ;
- scellement : témoin écrit et concordant ; enregistrement d'un autre sceau
  refusé sans témoin ; relevé altéré jamais scellé ; adresse non HTTP refusée ;
- extraction : client passé en variable, jamais dans la requête ; aucune colonne
  d'audit lue ; client invalide refusé ;
- mode léger : clé AES de 32 octets, inchangée à la mise à jour ; volume monté ;
  clés emportées par le vidage ; commande `ancrage` ;
- Kubernetes : PVC et secret sur site, absents du SaaS ; commande `ancrage`.

La parité chart / mode léger (`compose_parity.py`) couvre
`QUALITOS_CRYPTO_KEY_DIR`.

## Références

- CLAUDE.md §11.3 (hashes seuls), §11.5, §18.2 #3, #5, #11.
- ADR [0011](./0011-pq-crypto-agility-signing.md), [0012](./0012-blockchain-anchoring-fabric.md),
  [0084](./0084-un-mode-leger-sur-un-serveur-sans-kubernetes.md),
  [0085](./0085-un-paquet-hors-ligne-signe-et-une-copie-hors-serveur.md).
