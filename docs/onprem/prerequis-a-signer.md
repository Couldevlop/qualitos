# Liste des prérequis d'une installation sur site — à signer

> À remplir par la DSI du client et à signer **avant** la date d'installation.
> Chaque ligne non cochée repousse l'installation : l'installateur contrôle ces
> points (`verifier`) et s'arrête sans rien modifier s'il en manque un.

Client : ........................................................
Site : ..........................................................
Mode retenu : ☐ léger (un serveur, Docker) ☐ Kubernetes
Version de QualitOS à installer : ..........
Date d'installation prévue : ..........

## 1. Serveur ou cluster

| # | Prérequis | Valeur attendue | Fait | Commentaire du client |
| --- | --- | --- | --- | --- |
| 1.1 | Système | Linux 64 bits (mode léger) ; ou Kubernetes 1.29+ avec ingress-nginx et une classe de stockage persistant | ☐ | |
| 1.2 | Docker (mode léger) | Docker 24+ et `docker compose` v2 | ☐ | |
| 1.3 | Processeur | Voir le dossier de dimensionnement (4 vCPU au minimum) | ☐ | |
| 1.4 | Mémoire | 16 Go avec le modèle d'IA sur le serveur, 8 Go sinon | ☐ | |
| 1.5 | Disque | Voir le dossier de dimensionnement ; SSD conseillé | ☐ | |
| 1.6 | Outils | `python3`, `openssl` 3.0+, `curl` ; `kubectl` et `helm` en mode Kubernetes | ☐ | |
| 1.7 | Accès administrateur | Un compte `sudo` (ou administrateur du cluster) pour l'installateur, le jour de l'installation | ☐ | |

## 2. Réseau

| # | Prérequis | Valeur attendue | Fait | Commentaire |
| --- | --- | --- | --- | --- |
| 2.1 | Nom d'hôte | Un nom DNS (ex. `qualitos.client.local`) qui pointe vers le serveur ou l'ingress | ☐ | |
| 2.2 | Ports | 443 et 80 libres sur le serveur (mode léger) | ☐ | |
| 2.3 | Certificat TLS | Certificat et clé PEM pour ce nom, émis par l'autorité du site, en cours de validité | ☐ | |
| 2.4 | Accès Internet | ☐ oui (images et modèle d'IA téléchargés) ☐ non (paquet hors ligne remis par l'éditeur) | ☐ | |
| 2.5 | Registre d'images (mode Kubernetes, ou mode léger avec miroir) | Adresse et identifiants du registre du site | ☐ | |
| 2.6 | Messagerie | Serveur SMTP du client, compte d'envoi (pour les notifications) | ☐ | |

## 3. Identité

| # | Prérequis | Valeur attendue | Fait | Commentaire |
| --- | --- | --- | --- | --- |
| 3.1 | Administrateur QualitOS | Adresse électronique de la personne qui administrera l'application | ☐ | |
| 3.2 | Second facteur | L'administrateur dispose d'une application TOTP (exigée à la première connexion) | ☐ | |
| 3.3 | Annuaire (optionnel) | URL LDAPS, DN des utilisateurs, compte de liaison en lecture seule | ☐ | |

## 4. Licence

| # | Prérequis | Fait |
| --- | --- | --- |
| 4.1 | Fichier de licence `.lic` reçu de l'éditeur, au nom du client | ☐ |
| 4.2 | Modules et nombre de places conformes au bon de commande | ☐ |

## 5. Exploitation

| # | Prérequis | Fait | Commentaire |
| --- | --- | --- | --- |
| 5.1 | Emplacement des vidages (`QOS_BACKUP_DIR`) désigné, de préférence sur un montage distinct du disque système | ☐ | |
| 5.2 | Copie hors serveur : stockage S3 (HTTPS, verrouillage d'objets conseillé) ☐ fourni ☐ refusé — le client accepte alors qu'une perte du serveur emporte les pièces jointes | ☐ | |
| 5.3 | Sauvegarde du dossier `/opt/qualitos` (secrets `.env`, certificat, licence) par les moyens du site | ☐ | |
| 5.4 | Supervision du serveur (disque, mémoire, disponibilité du port 443) par les moyens du site | ☐ | |
| 5.5 | Personne désignée pour le test de restauration trimestriel | ☐ | |

## 6. Ce que le client reconnaît

En signant, le client reconnaît avoir lu le dossier d'architecture, et en
particulier que l'installation sur site :

- ne comporte **pas de haute disponibilité** ;
- ancre ses preuves d'intégrité par un **relevé scellé** exporté par le site et
  inscrit au consortium par l'éditeur, et non par un nœud blockchain sur site
  (ADR 0161, branche `feat/onprem-ancrage-blockchain` non encore fusionnée) ;
- fonctionne **sans Kafka** ;
- ne sauvegarde pas les pièces jointes hors du serveur sans la copie hors
  serveur du point 5.2.

| | Client | Éditeur ou intégrateur |
| --- | --- | --- |
| Nom | | |
| Fonction | | |
| Date | | |
| Signature | | |
