# Protocole d'installation à blanc (O1)

> Objet : installer QualitOS sur site, de bout en bout, sur un serveur vierge
> qui ressemble à celui d'un client, **avant** la première installation chez un
> client. Le but est de trouver ce qui casse quand personne de l'équipe n'est
> derrière le clavier, et de mesurer les chiffres que la documentation donne
> aujourd'hui comme valeurs de départ (dimensionnement, durée d'installation,
> durée de restauration).
>
> Le protocole se déroule deux fois : une fois en **mode léger**, une fois en
> **mode Kubernetes** (k3s). Chaque passage se fait **sans Internet** pour le
> serveur (paquet hors ligne), car c'est le cas le plus contraint.

## 1. Conditions

| Élément | Valeur imposée | Valeur relevée |
| --- | --- | --- |
| Serveur | Machine virtuelle neuve, 4 vCPU, 16 Go, 100 Go SSD | |
| Système | [distribution et version cibles des clients] | |
| Réseau | Aucun accès sortant depuis le serveur | |
| Opérateur | Une personne qui n'a pas écrit les scripts d'installation | |
| Documents fournis à l'opérateur | `docs/runbooks/installation-on-premise.md`, `docs/onprem/prerequis-a-signer.md` — et rien d'autre | |
| Version | [x.y.z], paquet hors ligne signé | |
| Annuaire | Un annuaire LDAP de test avec 3 comptes | |

L'opérateur note **chaque** question qu'il a dû poser, chaque commande qu'il a
dû deviner et chaque message d'erreur qu'il n'a pas compris : ce sont les
résultats principaux du protocole.

## 2. Déroulé

| N° | Étape | Commande ou action | Attendu | Durée | Résultat |
| --- | --- | --- | --- | --- | --- |
| 1 | Remplir les prérequis | `prerequis-a-signer.md` | Toutes les cases vérifiables sont vérifiées | | |
| 2 | Copier le paquet hors ligne | support amovible ou copie interne | Dossier complet | | |
| 3 | Vérifier le paquet | commandes du runbook | Signature et empreintes vérifiées | | |
| 4 | Préparer `qualitos.conf` | depuis `qualitos.conf.example` | Aucun réglage incompris | | |
| 5 | Contrôler | `qualitos-compose.sh verifier qualitos.conf` | Aucun refus, ou refus compréhensibles et corrigés | | |
| 6 | Installer | `qualitos-compose.sh installer qualitos.conf <version>` | « 7/7 Terminé », aucun avertissement | | |
| 7 | Première connexion administrateur | navigateur | Enrôlement du second facteur demandé, puis accès | | |
| 8 | Relier l'annuaire | section du runbook | Un compte LDAP se connecte | | |
| 9 | Inviter un membre, un auditeur externe | *Administration › Équipe* | Comptes créés ; l'auditeur externe a une date de fin | | |
| 10 | Usage de base | créer une NC, une CAPA, déposer une pièce jointe | Enregistré, pièce relue | | |
| 11 | Vidage | `qualitos-compose.sh sauvegarder qualitos.conf` | Dossier daté, 4 vidages + `globals.sql` | | |
| 12 | Restaurer | Mode léger : `docs/runbooks/restauration-sur-site.md`. Mode Kubernetes : la commande de restauration n'existe pas encore ; noter l'écart et dérouler à la main `docs/runbooks/sauvegarde-et-restauration.md` | Les données de l'étape 10 retrouvées après une modification annulée | | |
| 13 | Mettre à jour | `installer` avec la version suivante (ou la même, rejouée) | Vidage de sûreté pris ; données intactes | | |
| 14 | Redémarrer le serveur | `reboot` | Tous les services reviennent seuls | | |
| 15 | Licence échue | (copie de test) poser une licence échue | Lecture seule, bandeau explicite | | |

## 3. Mesures à relever

| Mesure | Méthode | Valeur |
| --- | --- | --- |
| Durée totale d'installation (étapes 3 à 6) | chronomètre | |
| Durée de la restauration (étape 12) | chronomètre | |
| Mémoire utilisée au repos, après l'étape 10 | `docker stats --no-stream` / `kubectl top pods` | |
| Mémoire au pic pendant une question à l'assistant d'IA | idem, pendant la requête | |
| Disque occupé après installation | `df -h` ; taille des volumes | |
| Taille des vidages du jour | `du -sh QOS_BACKUP_DIR/<date>` | |
| Temps de réponse ressenti des écrans de liste | noté par l'opérateur | |

## 4. Ce que le protocole produit

1. La liste des écarts (§5), chacun avec une gravité et un responsable.
2. Les corrections à apporter :
   - au tableau de dimensionnement (`docs/onprem/architecture-et-dimensionnement.md`, §3) ;
   - à la durée d'interruption (RTO) du plan de reprise
     (`docs/onprem/plan-reprise-activite.md`, §2) ;
   - à la fenêtre annoncée dans la procédure de mise à jour ;
   - au runbook d'installation, pour chaque question posée par l'opérateur.
3. Une décision : **prêt pour une première installation chez un client**, ou
   non, avec les écarts bloquants à lever avant.

## 5. Écarts

| N° | Étape | Constat | Gravité (bloquant / gênant / mineur) | Correction | Responsable | Statut |
| --- | --- | --- | --- | --- | --- | --- |
| | | | | | | |

## 6. Conclusion

| Mode | Date | Opérateur | Décision | Signé par |
| --- | --- | --- | --- | --- |
| Léger | | | | |
| Kubernetes | | | | |
