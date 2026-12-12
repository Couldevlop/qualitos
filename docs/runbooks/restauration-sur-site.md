# Restaurer une installation QualitOS sur site

Ce runbook s'adresse à l'exploitant **du client** : la DSI qui héberge QualitOS
en mode léger (`qualitos-compose.sh`, ADR 0084). Il ne vise pas les clusters de
l'éditeur ; pour eux, voir `sauvegarde-et-restauration.md`.

## Ce qui est sauvegardé, et ce qui ne l'est pas

| Donnée | Sauvegardée ? | Où | Restaurée par `restaurer` ? |
| --- | --- | --- | --- |
| Bases `qualitos_core`, `qualitos_quality`, `qualitos_iot` | Oui : au démarrage du service `backup`, puis toutes les 24 h | `QOS_BACKUP_DIR` (par défaut `/opt/qualitos/sauvegardes/AAAA-MM-JJ/`) | **Oui** |
| Base `keycloak` (comptes, mots de passe, seconds facteurs, réglages du realm) | Oui, même vidage | idem | **Oui** |
| Rôles PostgreSQL (`globals.sql`) | Oui, même vidage | idem | **Oui** |
| Pièces jointes et preuves (MinIO) | **Seulement** si la copie hors serveur est active (`QOS_BACKUP_S3_URL`) | stockage S3 du client | **Non** — procédure manuelle ci-dessous |
| Index documentaire de l'IA (Qdrant) | Non | — | Non — se reconstitue par réindexation |
| Modèles d'IA (Ollama) | Non : ils se téléchargent ou viennent du paquet hors ligne | — | Non |
| `.env` (secrets), certificat, licence | **Non** | `/opt/qualitos` | Non — à sauvegarder par le client avec le serveur |

Les vidages sont conservés **14 jours** sur le serveur. Ils protègent contre une
erreur humaine, une mise à jour ratée, une corruption logique. Ils ne protègent
**pas** contre la perte du serveur : recopiez `QOS_BACKUP_DIR` et
`/opt/qualitos/.env` hors du serveur, ou activez la copie hors serveur.

## Avant de restaurer

1. Prévenez les utilisateurs : l'application est arrêtée pendant la
   restauration, et **tout ce qui a été saisi après la date du vidage est perdu**.
2. Choisissez le jour : `ls /opt/qualitos/sauvegardes/`. Un dossier contient
   `globals.sql` et quatre fichiers `.dump`.
3. Vérifiez l'espace disque : il faut au moins deux fois la taille du dossier du
   jour (mise à part du vidage restauré + vidage de sûreté de l'état actuel).

## Restaurer les bases

```sh
sudo ./infra/onprem/compose/qualitos-compose.sh restaurer qualitos.conf 2026-12-10
```

La commande :

1. contrôle le vidage (présence des quatre bases et des rôles, aucun fichier de
   moins de 1 Kio) et s'arrête **sans rien modifier** s'il est incomplet ;
2. demande de taper `RESTAURER` (ou `QOS_CONFIRMER=oui` pour un usage scripté) ;
3. met le vidage choisi à part dans `sauvegardes/restauration-<horodatage>/` ;
4. prend un **vidage de sûreté** de l'état actuel — c'est votre retour arrière.
   S'il échoue, la commande s'arrête sans rien modifier ;
5. arrête l'application (PostgreSQL et le service de sauvegarde restent en
   marche), recrée les rôles, puis supprime et recrée chaque base depuis le
   vidage ;
6. redémarre tout et attend que Keycloak soit prêt.

Durée indicative : quelques minutes pour quelques centaines de Mo de vidage.
Elle n'a pas encore été mesurée sur une installation réelle (voir le protocole
O1, `docs/onprem/protocole-installation-a-blanc.md`).

## Revenir en arrière

Le vidage de sûreté porte la date du jour. Pour annuler une restauration,
restaurez ce jour-là :

```sh
sudo ./infra/onprem/compose/qualitos-compose.sh restaurer qualitos.conf $(date -u +%F)
```

## Restaurer les pièces jointes (si la copie hors serveur est active)

Les pièces jointes ne sont pas dans les vidages locaux. Si
`QOS_BACKUP_S3_URL` est renseigné, la copie quotidienne les recopie dans
`<bucket>/<préfixe>/pieces-jointes` (script `infra/k8s/deps/61-backup-offsite.yaml`).
C'est un **miroir de l'état le plus récent**, pas une suite de copies datées :
il ne permet pas de revenir à l'état d'un jour précis, et un fichier supprimé
localement y reste.

Pour remettre les pièces jointes sur le serveur :

```sh
cd /opt/qualitos
docker compose --profile hors-site run --rm --entrypoint sh backup-offsite -c '
  reste="${QOS_BACKUP_S3_URL#*://}"; hote="${reste%%/*}"; chemin="${reste#*/}"
  mc alias set dest "https://$hote" "$QOS_BACKUP_S3_ACCESS_KEY" "$QOS_BACKUP_S3_SECRET_KEY" >/dev/null &&
  mc alias set qos "$MINIO_URL" "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD" >/dev/null &&
  mc mirror --overwrite "dest/$chemin/pieces-jointes" qos/qualitos-evidence'
```

**Cette étape n'est pas outillée ni testée** par la commande `restaurer` :
faites-la avec le support de l'éditeur la première fois.

## Après la restauration

- Connectez-vous avec un compte administrateur et ouvrez quelques dossiers
  récents de la date restaurée.
- Les comptes et seconds facteurs sont ceux de la date du vidage : un
  utilisateur créé depuis devra être recréé.
- L'index documentaire de l'IA ne reflète plus les documents : réindexez-les.

## Tester la restauration chaque trimestre

Une sauvegarde qui n'a jamais été restaurée n'est pas une sauvegarde. Chaque
trimestre, sur un serveur de test installé avec la **même version** :

1. copiez un dossier de vidage du serveur de production vers le serveur de test ;
2. lancez `restaurer` ;
3. notez dans le registre d'exploitation : date, jour restauré, durée, contrôles
   faits, anomalies ;
4. détruisez le serveur de test (il contient des données de production).
