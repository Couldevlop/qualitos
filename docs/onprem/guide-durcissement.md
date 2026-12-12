# Guide de durcissement — QualitOS sur site

> Pour l'équipe sécurité et l'exploitant du client. La première partie dit ce que
> l'installation pose d'elle-même ; la seconde, ce qui reste à la charge du site.
> Chaque point de la seconde partie est à cocher avant la mise en service.

## 1. Ce que l'installation pose d'elle-même

### Réseau

- **Un seul point d'entrée** : le service `proxy` (nginx) publie 443, et 80 pour
  la seule redirection vers 443. Aucun autre service ne publie de port sur le
  réseau : PostgreSQL, MinIO, Qdrant, Ollama et les API ne sont joignables que
  depuis le réseau interne de Docker (mode léger) ou du cluster.
- **Keycloak** écoute en plus sur `127.0.0.1:18080` (`QOS_KEYCLOAK_ADMIN_PORT`),
  la boucle locale du serveur : l'installateur le configure d'ici. Ce port n'est
  pas joignable depuis le réseau.

### Chiffrement en transit

- TLS 1.2 et 1.3 seulement sur le proxy ; en-tête HSTS d'un an.
- Le certificat est fourni par le client (`QOS_TLS_CERT`, `QOS_TLS_KEY`) ;
  `qualitos-compose.sh verifier` refuse un certificat échu, qui ne couvre pas le
  nom d'hôte ou ne correspond pas à sa clé.
- Les pièces jointes sont servies avec des en-têtes durcis (`Content-Security-Policy:
  sandbox`, `nosniff`, `no-referrer`, `no-store`).

### Conteneurs (mode léger)

- `no-new-privileges` et toutes les capacités Linux retirées (`cap_drop: ALL`)
  sur les services applicatifs ; système de fichiers en lecture seule là où le
  service n'écrit pas.
- Images épinglées par version ; en site sans Internet, le paquet hors ligne est
  vérifié avant tout chargement (signature de l'éditeur sur `SHA256SUMS`, puis
  empreinte de chaque fichier).

### Secrets

- Aucun mot de passe applicatif dans `qualitos.conf`. Ils sont tirés au hasard à
  la première installation et gardés dans `/opt/qualitos/.env` (droits `600`,
  dossier `700`) en mode léger, dans des secrets Kubernetes sinon.
- Ils ne changent pas d'une mise à jour à l'autre ; ne pas les modifier à la main.

### Comptes et authentification

- Second facteur (TOTP) **obligatoire** à la connexion pour les rôles
  `super_admin`, `admin_tenant`, `consultant` et `external_auditor` (ADR 0059,
  ADR 0159). Il est posé par l'installation (`infra/keycloak/apply-step-up.sh`).
- L'accès d'un auditeur externe se ferme de lui-même à la date fixée par
  l'administrateur (ADR 0159).
- Les actions sensibles (signature, validation) demandent une authentification
  récente de niveau renforcé.

### Licence

- Vérifiée **hors ligne**, par double signature (Ed25519 et ML-DSA-65) : aucun
  appel vers l'éditeur.

### Journalisation

- Chaque action métier est journalisée dans la base (piste d'audit chaînée par
  empreinte SHA-256, en ajout seul). Les journaux techniques des services sortent en JSON sur
  la sortie standard des conteneurs.

## 2. À la charge du site — liste à cocher

### Système hôte

- [ ] Système d'exploitation maintenu par son éditeur, correctifs de sécurité
      appliqués au moins une fois par mois.
- [ ] Accès SSH par clé seulement, sans connexion directe de `root`.
- [ ] Pare-feu de l'hôte : entrant 443 (et 80) seulement depuis les réseaux
      utilisateurs ; SSH depuis le réseau d'administration seulement.
- [ ] Le groupe `docker` ne contient que les administrateurs du serveur (il donne
      l'équivalent de `root`).
- [ ] Horloge synchronisée (NTP) : l'échéance des auditeurs externes, la
      validité des jetons et la licence en dépendent.
- [ ] Disque chiffré au repos si la politique du site l'exige (LUKS, chiffrement
      du SAN ou de l'hyperviseur). **QualitOS ne chiffre pas lui-même les volumes.**

### Sauvegardes

- [ ] `QOS_BACKUP_DIR` sur un montage distinct du disque de données, ou recopié
      chaque jour hors du serveur.
- [ ] Les pièces jointes (volume `minio-data`) sauvegardées par le site : seule
      la copie hors serveur optionnelle les recopie (voir
      `plan-reprise-activite.md`).
- [ ] Test de restauration trimestriel fait et consigné
      (`docs/runbooks/restauration-sur-site.md`).

### Identités

- [ ] Annuaire de l'entreprise relié en LDAPS (pas en LDAP clair).
- [ ] Compte de liaison à l'annuaire en lecture seule.
- [ ] Le compte administrateur de Keycloak, créé à l'installation, n'est utilisé
      que pour l'exploitation ; son mot de passe est dans le coffre du site.
- [ ] Revue trimestrielle des comptes à rôle `admin_tenant` et des auditeurs
      externes encore ouverts.

### Supervision

- [ ] Les journaux des conteneurs sont collectés par l'outil du site
      (`docker compose logs`, ou le collecteur du cluster).
- [ ] Alerte sur l'espace disque (base, pièces jointes, sauvegardes).
- [ ] Alerte si aucun vidage n'a été produit depuis plus de 26 heures.
- [ ] Alerte sur l'échéance du certificat TLS et sur celle de la licence.

### Mises à jour

- [ ] Abonnement aux avis de sécurité de l'éditeur
      (`sbom-et-divulgation-vulnerabilites.md`).
- [ ] Versions correctives de sécurité installées dans le délai convenu au
      contrat (`procedure-mise-a-jour.md`).

## 3. Ce qui n'est pas fourni

- **Pas de haute disponibilité** : une réplique par service.
- **Pas de nœud blockchain sur site** : l'ancrage passe par un relevé scellé,
  exporté par le site et inscrit au consortium par l'éditeur (ADR 0161, branche `feat/onprem-ancrage-blockchain` non encore fusionnée). Le volume
  des clés d'ancrage (`cles-ancrage`) et la clé `QUALITOS_CRYPTO_AES_KEY_BASE64`
  se protègent comme un secret : sans eux, les reçus déjà signés ne se
  vérifient plus.
- **Pas de Kafka** : la diffusion d'événements est désactivée
  (`QUALITOS_KAFKA_ENABLED=false`).
- **Pas de pare-feu applicatif (WAF) en mode léger.** En mode Kubernetes, il
  suppose que le contrôleur d'ingress autorise les annotations « snippet »
  (`QOS_WAF=true`).
- **Pas de chiffrement des volumes** par l'application (voir §2).
