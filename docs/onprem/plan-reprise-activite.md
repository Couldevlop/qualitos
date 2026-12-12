# Plan de reprise d'activité — QualitOS sur site

> Ce plan décrit ce qui est sauvegardé, ce qui se perd selon le sinistre, et
> comment on revient. Il se complète avec les noms et les numéros du site (§6),
> puis s'éprouve par un exercice au moins une fois par an (§7).

## 1. Ce qui est sauvegardé, et par qui

| Donnée | Où elle vit | Sauvegarde fournie | Fréquence, rétention |
| --- | --- | --- | --- |
| Bases `qualitos_core`, `qualitos_quality`, `qualitos_iot`, `keycloak` | Volume `postgres-data` | Vidage `pg_dump -Fc` par le service `backup`, plus les rôles (`globals.sql`) | Quotidienne, 14 jours, dans `QOS_BACKUP_DIR/<AAAA-MM-JJ>/` |
| Pièces jointes et preuves | Volume `minio-data` | **Aucune sur le serveur.** Copie hors serveur seulement si `QOS_BACKUP_S3_URL` est renseigné (service `backup-offsite`) | Quotidienne, sans effacement côté destination |
| Index documentaire de l'IA | Volume `qdrant-data` | Aucune : il se reconstruit à partir des documents | — |
| Modèle d'IA | Volume `ollama-models` | Aucune : il se retélécharge, ou se recharge depuis le paquet hors ligne | — |
| Secrets générés | `/opt/qualitos/.env` | **Aucune.** À recopier dans le coffre du site après la première installation | Une fois |
| Configuration | `qualitos.conf`, certificat, licence | Aucune : documents du site | À chaque changement |

**Sans le fichier `.env` d'origine, les vidages ne se rechargent pas tels quels
dans une nouvelle installation** : les mots de passe des bases et le secret de
Keycloak y sont. Le garder dans le coffre du site est une condition du plan.

## 2. Objectifs

| | Valeur | Ce qui la fixe |
| --- | --- | --- |
| Perte de données maximale (RPO) | **24 heures** | Un vidage par jour. Un vidage immédiat (`qualitos-compose.sh sauvegarder`) la réduit avant une opération risquée. |
| Durée d'interruption (RTO) | **[à mesurer]** | Durée de la restauration, mesurée au premier exercice (§7). Elle dépend de la taille des bases et du matériel. |

Ces valeurs valent pour le mode sur site. Les objectifs de la plateforme SaaS
(RPO < 5 min, RTO < 1 h) **ne s'appliquent pas** : il n'y a ni réplication
continue ni seconde instance.

## 3. Scénarios

### A. Erreur humaine ou donnée corrompue, serveur intact

Restaurer le vidage de la veille (ou d'un jour antérieur) :
`docs/runbooks/restauration-sur-site.md`. La commande prend d'abord un vidage
de sûreté de l'état courant : on peut revenir en arrière.

Perte : ce qui a été saisi depuis le vidage restauré.

### B. Mise à jour qui échoue

Les migrations de schéma ne se défont pas. L'installation prend un vidage de
sûreté juste avant de mettre à jour ; revenir à la version précédente, c'est
réinstaller cette version puis restaurer ce vidage
(`procedure-mise-a-jour.md`, §5).

### C. Perte du serveur, sauvegardes intactes ailleurs

1. Préparer un serveur qui respecte les prérequis.
2. Reposer `qualitos.conf`, le certificat, la licence et le fichier `.env`
   d'origine dans `/opt/qualitos/`.
3. Installer **la même version** que celle du vidage.
4. Copier le dossier du vidage dans `QOS_BACKUP_DIR`, puis restaurer.
5. Recharger les pièces jointes depuis la copie hors serveur (procédure manuelle,
   dans le runbook de restauration).

Perte : ce qui a été saisi depuis le dernier vidage, et les pièces jointes
déposées depuis la dernière copie hors serveur.

### D. Perte du serveur avec ses sauvegardes

Si `QOS_BACKUP_DIR` était sur le même disque et que la copie hors serveur
n'était pas en place : **les données sont perdues**. Seule une sauvegarde du
site (image de la machine virtuelle, sauvegarde de baie) peut alors servir. Ce
scénario est la raison de la case « sauvegardes hors du serveur » des
prérequis.

### E. Rançongiciel

Comme C, sur un serveur reconstruit à neuf, avec un vidage antérieur à
l'intrusion. La copie hors serveur doit être sur un stockage à verrouillage
d'objets (WORM) pour ne pas être chiffrée elle aussi. Changer ensuite tous les
mots de passe d'administration et faire se reconnecter les utilisateurs.

## 4. Ce qui n'est pas couvert

- Aucune bascule automatique : pas de seconde instance, pas de réplication.
- Pas de restauration à un instant précis entre deux vidages (pas d'archivage des
  journaux de transactions).
- La restauration des pièces jointes n'est pas outillée : elle se fait à la
  main depuis la copie hors serveur.

## 5. Après une reprise

- Vérifier la connexion d'un administrateur et d'un utilisateur de l'annuaire.
- Ouvrir un dossier récent (NC, CAPA) et une pièce jointe.
- Contrôler la licence (*Administration › Licence*).
- Prévenir les utilisateurs de la période de saisie perdue, pour qu'ils la
  reprennent.
- Consigner l'incident : cause, durée, données perdues.

## 6. Contacts

| Rôle | Nom | Téléphone | Suppléant |
| --- | --- | --- | --- |
| Responsable du plan (client) | | | |
| Exploitant du serveur | | | |
| Responsable des sauvegardes | | | |
| Support de l'éditeur | | | |
| Intégrateur | | | |

## 7. Exercice

Une fois par an au moins, et après tout changement de serveur : dérouler le
scénario C sur un serveur de test, chronométrer, et reporter la durée en RTO
(§2). Le test de restauration trimestriel du runbook en est la version courte.

| Date | Scénario | Durée mesurée | Écarts constatés | Signé par |
| --- | --- | --- | --- | --- |
| | | | | |
