# Procédure de mise à jour — QualitOS sur site

> Pour l'exploitant du client ou l'intégrateur. La même commande installe et met
> à jour ; ce document dit ce qu'il faut faire autour.

## 1. Avant : préparer

1. **Lire les notes de version** de la version cible, et celles de chaque version
   sautée. Y repérer les changements de prérequis et les actions demandées.
2. **Vérifier l'espace disque** : au moins deux fois la taille des vidages du
   jour dans `QOS_BACKUP_DIR`, plus la taille des nouvelles images (≈ [n] Go).
3. **Récupérer la version** :
   - site connecté : rien à faire, les images sont tirées du registre ;
   - site sans Internet : copier le paquet hors ligne de la version, et renseigner
     `QOS_BUNDLE=<dossier>` dans `qualitos.conf`. Il est vérifié avant tout
     chargement (signature de l'éditeur, puis empreinte de chaque fichier).
4. **Annoncer une fenêtre d'interruption** aux utilisateurs : les services
   redémarrent ; compter [15 à 30 min], à confirmer au premier passage.
5. **Prendre la mesure du retour arrière** : noter la version en place
   (`qualitos-compose.sh etat qualitos.conf`).

## 2. Mettre à jour

Mode léger :

```bash
sudo ./infra/onprem/compose/qualitos-compose.sh verifier  qualitos.conf
sudo ./infra/onprem/compose/qualitos-compose.sh installer qualitos.conf <version>
```

Mode Kubernetes :

```bash
./infra/onprem/install.sh qualitos.conf <version>
```

Ce que fait la commande en mode léger, dans l'ordre de ses étapes affichées :

1. Contrôle des prérequis, du certificat, et pose des fichiers de l'installation.
2. **Vidage de sûreté** de toutes les bases (étape « 2bis/7 »), si la base
   tourne déjà.
3. Images de la nouvelle version (registre ou paquet hors ligne).
4. Redémarrage de la base, de Keycloak et du stockage.
5. Configuration de Keycloak : second facteur, paliers d'authentification,
   mappeurs du jeton.
6. Redémarrage de l'application ; les migrations de schéma s'appliquent au
   démarrage des API.

**Lire la sortie.** Deux avertissements n'arrêtent pas la commande et demandent
une action :

- « le vidage de sûreté a échoué : aucun retour arrière possible sur la base » :
  interrompre, prendre un vidage à la main (`qualitos-compose.sh sauvegarder
  qualitos.conf`), puis relancer ;
- « paliers d'authentification non posés » : relancer la commande ; tant que
  ce n'est pas fait, les approbations qui demandent une authentification
  renforcée sont refusées, et les auditeurs externes n'entrent plus (leur date
  de fin n'est pas publiée dans le jeton, ADR 0159).

## 3. Après : vérifier

| Vérification | Comment | Attendu |
| --- | --- | --- |
| Version | `qualitos-compose.sh etat qualitos.conf` | La version cible sur les cinq services applicatifs |
| Santé | même commande | Tous les services « healthy » |
| Connexion | Un administrateur, puis un compte de l'annuaire | Connexion, second facteur demandé à l'administrateur |
| Données | Ouvrir un dossier récent et une pièce jointe | Présents et lisibles |
| Licence | *Administration › Licence* | Valide |

## 4. Sauter des versions

Les migrations de schéma s'enchaînent : une mise à jour de la version N à la
version N+3 applique celles de N+1, N+2 et N+3 dans l'ordre. Il n'est pas
nécessaire d'installer chaque version intermédiaire, **sauf si une note de
version le demande**.

## 5. Revenir en arrière

Les migrations de schéma **ne se défont pas** : réinstaller l'ancienne version
sur une base migrée n'est pas supporté. Revenir en arrière, c'est :

1. Réinstaller la version précédente :
   `qualitos-compose.sh installer qualitos.conf <version précédente>`.
2. Restaurer le vidage de sûreté pris à l'étape 2 :
   `docs/runbooks/restauration-sur-site.md`.

Ce qui a été saisi entre la mise à jour et le retour arrière est perdu.

## 6. Versions correctives de sécurité

Elles suivent la même procédure. L'éditeur les annonce par un avis de sécurité
(`sbom-et-divulgation-vulnerabilites.md`) ; le délai d'installation côté client
est fixé au contrat (`modele-sla.md`, §4).

## 7. Registre

| Date | De la version | À la version | Fait par | Vidage de sûreté (dossier) | Vérifications §3 |
| --- | --- | --- | --- | --- | --- |
| | | | | | |
