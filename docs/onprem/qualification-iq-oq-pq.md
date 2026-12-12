# Qualification de l'installation — modèles IQ / OQ / PQ

> Modèles de protocole pour les sites qui qualifient leurs systèmes informatisés
> (BPF, ISO 13485, GAMP 5). Ils se remplissent sur l'installation réelle. Les
> attendus renvoient à ce que fait le logiciel livré ; le site ajoute ses propres
> cas d'usage en PQ. Un écart se consigne en fin de chaque protocole, avec sa
> résolution, avant la signature.
>
> L'éditeur fournit ces modèles. **La qualification, son évaluation de risque et
> sa conclusion appartiennent au client.**

En-tête commun à chaque protocole :

| | |
| --- | --- |
| Système | QualitOS, version [x.y.z] |
| Site, serveur | [nom, adresse IP, système d'exploitation] |
| Mode | [léger / Kubernetes] |
| Licence | [référence, modules] |
| Rédigé par / vérifié par / approuvé par | |

---

## IQ — Qualification d'installation

Objet : montrer que ce qui est installé est ce qui a été livré, et que
l'installation respecte les prérequis.

| N° | Vérification | Méthode | Attendu | Constaté | Conforme |
| --- | --- | --- | --- | --- | --- |
| IQ-01 | Prérequis signés | `prerequis-a-signer.md` | Signé, toutes cases cochées | | |
| IQ-02 | Intégrité du paquet livré | `openssl pkeyutl -verify …` puis `sha256sum -c SHA256SUMS` (runbook d'installation) | Signature et empreintes vérifiées | | |
| IQ-03 | Version installée | `qualitos-compose.sh etat qualitos.conf` | Version [x.y.z] sur `api-core`, `api-quality-engine`, `api-iot-hub`, `ai-service`, `web` | | |
| IQ-04 | Contrôle d'installation | `qualitos-compose.sh verifier qualitos.conf` | Aucun refus | | |
| IQ-05 | Services démarrés | `qualitos-compose.sh etat qualitos.conf` | Tous les services « healthy » | | |
| IQ-06 | Ports exposés | `ss -tlnp` sur le serveur | 443 et 80 publics ; 18080 sur `127.0.0.1` seulement ; rien d'autre | | |
| IQ-07 | Certificat TLS | Navigateur sur `https://[hôte]` | Certificat du site, valide, sans alerte | | |
| IQ-08 | Droits sur les secrets | `stat -c '%a' /opt/qualitos /opt/qualitos/.env` | `700` et `600` | | |
| IQ-09 | Secrets mis au coffre | Procédure du site | Copie de `.env` dans le coffre, date | | |
| IQ-10 | Licence | *Administration › Licence* | Valide, modules attendus, échéance [date] | | |
| IQ-11 | Sauvegarde produite | `ls QOS_BACKUP_DIR/<date>/` le lendemain | `globals.sql` + 4 vidages non vides | | |
| IQ-12 | SBOM de la version | Fichiers SPDX de la version | Présents, archivés au dossier de qualification | | |

---

## OQ — Qualification opérationnelle

Objet : montrer que les fonctions critiques marchent comme spécifié, sur cette
installation.

| N° | Fonction | Étapes | Attendu | Constaté | Conforme |
| --- | --- | --- | --- | --- | --- |
| OQ-01 | Connexion d'un utilisateur de l'annuaire | Se connecter avec un compte LDAP | Connexion acceptée, nom affiché | | |
| OQ-02 | Second facteur administrateur | Se connecter avec un compte `admin_tenant` | Code TOTP exigé ; sans code, refus | | |
| OQ-03 | Cloisonnement des rôles | Avec un compte `user`, ouvrir *Administration* | Accès refusé | | |
| OQ-04 | Auditeur externe borné | Inviter un auditeur externe avec une fin d'accès à J ; se connecter à J+1 | Refus à J+1 | | |
| OQ-05 | Piste d'audit | Créer puis modifier une NC ; ouvrir la piste d'audit | Les deux actions, l'auteur et l'heure | | |
| OQ-06 | Signature d'un document | Approuver un document soumis à signature | Authentification renforcée demandée ; signature enregistrée | | |
| OQ-07 | Pièce jointe | Déposer un PDF sur une NC, le rouvrir | Fichier identique ; un type refusé (ex. `.exe`) est rejeté | | |
| OQ-08 | Lecture seule sans licence valide | (Sur un serveur de test) retirer la licence | Bandeau « lecture seule », écritures refusées | | |
| OQ-09 | Vidage à la demande | `qualitos-compose.sh sauvegarder qualitos.conf` | Nouveau dossier daté, vidages non vides | | |
| OQ-10 | Restauration | Dérouler `docs/runbooks/restauration-sur-site.md` sur un serveur de test | Données du vidage retrouvées ; durée notée | | |
| OQ-11 | Horloge | Comparer l'heure du serveur à la référence du site | Écart < 1 s | | |
| OQ-12 | Fonctions d'IA (si sous licence) | Poser une question à l'assistant | Réponse avec ses sources | | |

---

## PQ — Qualification de performance

Objet : montrer que le système tient l'usage réel du site, sur une durée
convenue. Les scénarios sont **ceux du site** ; la table ci-dessous en donne la
forme.

| N° | Processus du site | Utilisateurs, volume | Durée d'observation | Critère d'acceptation | Résultat | Conforme |
| --- | --- | --- | --- | --- | --- | --- |
| PQ-01 | [ex. : traitement des NC d'une ligne] | [n utilisateurs, n NC / jour] | [4 semaines] | [aucun incident P1/P2 ; temps de réponse jugé acceptable par les utilisateurs] | | |
| PQ-02 | [ex. : revue documentaire mensuelle] | | | | | |
| PQ-03 | Sauvegardes | 1 vidage / jour | Toute la période | Aucun jour manquant | | |
| PQ-04 | Test de restauration | 1 | Dans la période | Réussi, durée < [RTO convenu] | | |

---

## Écarts

| N° | Protocole, étape | Description | Gravité | Résolution | Date de clôture |
| --- | --- | --- | --- | --- | --- |
| | | | | | |

## Conclusion et approbation

| | Nom, fonction | Date | Signature |
| --- | --- | --- | --- |
| Rédigé | | | |
| Vérifié | | | |
| Approuvé (assurance qualité du site) | | | |
