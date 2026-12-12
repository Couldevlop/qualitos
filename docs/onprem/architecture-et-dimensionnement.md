# Dossier d'architecture et de dimensionnement — QualitOS sur site

> Document remis à la DSI du client avant une installation sur site. Il décrit ce
> qui est installé, ce qu'il consomme et ce qui n'est pas fourni. Il s'appuie sur
> les ADR 0082 (édition et licence), 0083 (installation Kubernetes), 0084 (mode
> léger) et 0085 (paquet hors ligne).

## 1. Deux modes d'installation

| | Mode léger | Mode Kubernetes |
| --- | --- | --- |
| Commande | `infra/onprem/compose/qualitos-compose.sh` | `infra/onprem/install.sh` |
| Socle | Un serveur Linux, Docker 24+ et `docker compose` v2 | Un cluster Kubernetes (k3s convient sur un serveur seul), ingress-nginx, une classe de stockage persistant |
| Pour qui | Site, PME, établissement sans équipe Kubernetes | DSI qui exploite déjà Kubernetes |
| Haute disponibilité | Non | Non (une réplique par service, voir §5) |

Les deux modes installent les mêmes services, avec les mêmes variables
d'environnement : un banc (`infra/onprem/tests/compose_parity.py`) compare le
mode léger au chart Helm.

## 2. Les services installés

| Service | Rôle | Données persistantes |
| --- | --- | --- |
| `proxy` (nginx) | Seul point d'entrée : TLS, routes, en-têtes durcis. Publie 443, et 80 pour la seule redirection vers 443. | — |
| `web` | Application Angular (fichiers statiques) | — |
| `api-core` | Comptes, rôles, client, licence, messagerie, annuaire | Base `qualitos_core` |
| `api-quality-engine` | Moteur qualité (PDCA, 5S, Ishikawa, DMAIC, NC/CAPA, audits, documents…) | Base `qualitos_quality` |
| `api-iot-hub` | Réception des mesures des équipements | Base `qualitos_iot` |
| `ai-service` | Fonctions d'IA (assistant, recherche documentaire, détection d'anomalies) | — |
| `keycloak` | Authentification (OIDC), second facteur, liaison à l'annuaire de l'entreprise | Base `keycloak` |
| `postgres` (17) | Les quatre bases | Volume `postgres-data` |
| `minio` | Pièces jointes et preuves | Volume `minio-data` |
| `qdrant` | Index documentaire de l'IA (dérivé des documents) | Volume `qdrant-data` |
| `ollama` | Modèle de langage local — absent si le site fournit son propre serveur (`QOS_OLLAMA_URL`) | Volume `ollama-models` (≈ 6 Go) |
| `backup` | Vidage quotidien des quatre bases, 14 jours gardés | Dossier `QOS_BACKUP_DIR` |
| `backup-offsite` | Copie quotidienne hors serveur des vidages et des pièces jointes (si `QOS_BACKUP_S3_URL`) | — |

Flux réseau :

- **Entrant** : 443 (et 80, redirigé) vers `proxy` uniquement. Keycloak écoute
  en plus sur la boucle locale du serveur (`QOS_KEYCLOAK_ADMIN_PORT`, 18080 par
  défaut), pour que l'installateur le configure.
- **Sortant** : aucun flux n'est nécessaire au fonctionnement. Les flux possibles,
  tous optionnels : registre d'images (installation sans paquet hors ligne),
  téléchargement du modèle d'IA, annuaire LDAP(S) de l'entreprise, serveur de
  messagerie du client, stockage S3 de la copie hors serveur, serveur Ollama du
  site.
- La licence est vérifiée **hors ligne** (double signature Ed25519 + ML-DSA-65) :
  aucun appel à l'éditeur.

## 3. Dimensionnement

Les chiffres ci-dessous sont des **valeurs de départ**. Ils n'ont pas encore été
mesurés sur une installation réelle chez un client : le protocole d'installation
à blanc (O1) doit les confirmer, et ce tableau sera corrigé avec ses résultats.

| Profil | Utilisateurs actifs | Processeur | Mémoire | Disque |
| --- | --- | --- | --- | --- |
| Petit site, IA sur le serveur | jusqu'à 50 | 4 vCPU | 16 Go | 100 Go SSD |
| Petit site, IA fournie par le site | jusqu'à 50 | 4 vCPU | 8 Go | 80 Go SSD |
| Site moyen, IA sur le serveur | 50 à 250 | 8 vCPU | 32 Go | 250 Go SSD |

Ce qui fixe la mémoire : le modèle d'IA local (≈ 6 Go chargé) et les trois
services Java. Le contrôle des prérequis (`verifier`) avertit sous 16 Go quand le
modèle tourne sur le serveur.

Ce qui fixe le disque :

- les pièces jointes (MinIO), qui dépendent de l'usage — à estimer avec le client ;
- les vidages : 15 jours de vidages des quatre bases (14 gardés + celui du jour) ;
- le modèle d'IA (≈ 6 Go) et les images (≈ 5 Go par version, deux versions au
  plus pendant une mise à jour) ;
- les journaux des conteneurs, bornés à 5 × 20 Mo par service.

Sans GPU, une réponse de l'assistant d'IA prend de l'ordre de la minute sur
processeur. Un GPU ou un serveur Ollama du site raccourcit ce délai ; il n'est pas
requis.

## 4. Sécurité de la plateforme installée

- Chaque conteneur tourne sans privilège supplémentaire (`no-new-privileges`,
  capacités retirées), système de fichiers en lecture seule quand l'image le
  permet.
- Les secrets (base, Keycloak, MinIO, clients techniques) sont générés à la
  première installation dans `/opt/qualitos/.env`, lisible par root seulement.
  Ils ne sont jamais régénérés.
- TLS au proxy avec le certificat du site. Le trafic entre services reste sur le
  réseau Docker interne du serveur, en clair.
- Second facteur (TOTP) exigé pour l'administrateur.
- Voir le guide de durcissement (`guide-durcissement.md`) pour ce qui reste à
  la charge du site.

## 5. Ce qui n'est pas fourni sur site

| Fonction | Sur site | Pourquoi |
| --- | --- | --- |
| **Haute disponibilité** | **Non fournie.** Une réplique par service, une seule base PostgreSQL, pas de bascule automatique. | Aucun profil HA n'est livré ni testé. La continuité repose sur la sauvegarde et la restauration (voir le plan de reprise). |
| **Ancrage blockchain** (Hyperledger Fabric) | **Fourni par relevé scellé**, pas par un nœud sur site (ADR 0161, branche `feat/onprem-ancrage-blockchain` non encore fusionnée). | Le serveur signe (Ed25519 + ML-DSA-65, clés persistantes) et chaîne ses reçus d'ancrage. `qualitos-compose.sh ancrage` ou `install.sh ancrage` exporte un relevé fait d'empreintes seulement. L'éditeur en inscrit le sceau au consortium ; un site isolé le transmet sur support amovible. L'auditeur vérifie le relevé hors du serveur (`releve.py verifier`, Python et OpenSSL), puis interroge le registre. Le profil `fabric` n'est pas déployé sur site. |
| **Bus d'événements Kafka** | **Désactivé** (`QUALITOS_KAFKA_ENABLED=false`). | Les fonctions qui en dépendent (relais d'événements vers des systèmes tiers) ne sont pas disponibles. |
| Console de l'éditeur (clients, abonnements, factures, cabinets partenaires) | Absente | Un seul client par installation, défini par la licence (ADR 0082). |
| Supervision (Prometheus, Grafana, Loki) | Non incluse en mode léger | À brancher par le site (voir le guide de durcissement). |
| Sauvegarde de l'index d'IA (Qdrant) | Non | Index dérivé : il se reconstitue par réindexation. |

## 6. Versions de référence

| Composant | Version |
| --- | --- |
| PostgreSQL | 17 |
| Keycloak | 25 |
| Kubernetes (mode Kubernetes) | 1.29 ou plus récent demandé par le guide d'installation ; la plateforme SaaS vise 1.31+. |
| Docker (mode léger) | 24 ou plus récent, `docker compose` v2 |
| OpenSSL sur le poste d'installation | 3.0 ou plus récent (vérification du paquet hors ligne) |
