# Plan de réponse aux incidents de sécurité (mesures 5.24 à 5.28, 6.8)

| Version | Date | Propriétaire | Statut |
| --- | --- | --- | --- |
| 0.1 | 2026-12-11 | RSSI (à désigner) | Projet — à valider par la direction |

Ce plan concerne les incidents **du service QualitOS et de l'éditeur**. Le
module de registre des violations du produit (`apps/web/src/app/features/breach`)
peut servir d'**outil** pour tenir le registre ; il ne remplace pas ce plan.

## 1. Signalement

| Qui signale | Comment |
| --- | --- |
| Toute personne extérieure (client, chercheur, prospect) | `contact@qualitos.fr`, annoncé par `apps/site/.well-known/security.txt` (en ligne à `https://qualitos.fr/.well-known/security.txt` après fusion et déploiement du site) |
| Personnel de l'éditeur | Immédiatement au RSSI, par le même canal ou par téléphone |
| Fournisseur (hébergeur, GitHub, fournisseur d'IA) | Selon ses propres alertes ; le destinataire transmet au RSSI |

Toute personne qui constate un événement le signale **sans chercher à le
vérifier elle-même** ni à effacer de traces.

## 2. Détection

Sources disponibles aujourd'hui :

- alertes de la CI (Trivy, gitleaks, Semgrep) sur `.github/workflows/` ;
- piste d'audit en ajout seul, vérifiable
  (`docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md`) ;
- journaux de Keycloak et des pods (non centralisés, perdus au redémarrage :
  R-12).

**À produire** : supervision et alertes actives en préproduction (R-10),
vérification planifiée des chaînes d'audit, alerte en cas d'échec de sauvegarde.

## 3. Qualification

| Niveau | Critères | Exemples | Délai de prise en charge (à valider) |
| --- | --- | --- | --- |
| P1 Critique | Données de clients exposées, altérées ou perdues ; accès non autorisé à l'infrastructure ; fuite entre clients | Secret d'administration publié ; vidage copié hors du nœud ; nœud compromis | Immédiat |
| P2 Majeur | Service indisponible ; vulnérabilité exploitable sans preuve d'exploitation | OOM du nœud ; CVE Critique atteignable | 4 h ouvrées |
| P3 Mineur | Événement sans impact avéré | Tentatives de connexion répétées bloquées par l'anti-force-brute | 2 jours ouvrés |

Toute suspicion de **violation de données personnelles** est traitée comme P1
jusqu'à preuve du contraire.

## 4. Rôles

| Rôle | Mission | Titulaire |
| --- | --- | --- |
| Responsable de l'incident | Coordonne, décide, tient la main courante | RSSI (à désigner) |
| Responsable technique | Confine, analyse, restaure | **À décider** |
| Communication | Informe les clients et, si besoin, les autorités | Direction |
| Référent protection des données | Qualifie la violation au sens du RGPD, prépare les notifications | **À désigner** |

Dans une équipe réduite, une même personne peut tenir plusieurs rôles ; la
communication aux clients reste validée par la direction.

## 5. Déroulé

1. **Ouvrir la main courante** (heure, source, constats), dans
   `docs/smsi/preuves/` ou dans le registre de l'outil.
2. **Confiner** : révoquer les secrets en cause (`docs/runbooks/secrets-hygiene.md`,
   « Si un secret fuit »), désactiver les comptes concernés (la désactivation
   ferme les sessions, `docs/adr/0126-desactiver-n-est-pas-revoquer.md`),
   isoler la charge.
3. **Préserver les preuves** avant toute remise en état : export scellé de la
   piste d'audit (`docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md`),
   copie des journaux des pods et de Keycloak, empreinte des fichiers copiés.
4. **Qualifier** (§3) et décider des notifications (§6).
5. **Éradiquer et restaurer** : correctif, redéploiement par la CI, restauration
   (`docs/runbooks/sauvegarde-et-restauration.md`).
6. **Clore** : retour d'expérience sous 10 jours ouvrés, actions correctives
   dans le registre des risques.

## 6. Notifications

### 6.1 QualitOS sous-traitant (données des clients)

Le RGPD (art. 33.2) impose au sous-traitant d'alerter le responsable de
traitement **« dans les meilleurs délais »** après avoir pris connaissance d'une
violation. Engagement proposé de l'éditeur : **notifier le client concerné
dans les 24 heures** suivant la prise de connaissance, puis compléter
l'information au fil de l'enquête (**à valider** par la direction et à reporter
dans le DPA, en cours de rédaction : docs/contrats/).

C'est **le client**, responsable de traitement, qui notifie la CNIL sous
72 heures et, le cas échéant, les personnes concernées.

### 6.2 QualitOS responsable de traitement (comptes, prospects, personnel)

Notification à la **CNIL dans les 72 heures** après la prise de connaissance,
sauf si la violation n'est pas susceptible d'engendrer un risque pour les
personnes (art. 33.1) ; information des personnes si le risque est élevé
(art. 34). Toute violation, notifiée ou non, est consignée au registre.

### 6.3 Autres

- Signalement au CERT-FR ou au dépôt de plainte : selon la nature de l'attaque,
  décision de la direction.
- Fournisseurs concernés (hébergeur, GitHub) : dès que l'incident les implique.

## 7. Modèles

### 7.1 Notification initiale à un client

> Objet : [QualitOS] Incident de sécurité — notification initiale
>
> Madame, Monsieur,
>
> Le [date, heure UTC], nous avons pris connaissance d'un incident de sécurité
> susceptible de concerner les données de [organisation].
>
> Ce que nous savons : [nature de l'incident, catégories et volume approximatif
> de données et de personnes concernées].
> Ce que nous avons fait : [mesures de confinement].
> Ce que nous vous recommandons : [actions côté client].
> Conséquences probables : [évaluation à ce stade].
>
> Contact : [nom, fonction], contact@qualitos.fr.
> Nous vous tiendrons informés au plus tard le [date].

### 7.2 Fiche du registre des incidents

| Champ | Contenu |
| --- | --- |
| Identifiant | INC-AAAA-NN |
| Détection | Date, heure, source |
| Qualification | P1 / P2 / P3 ; violation de données personnelles oui/non |
| Actifs et clients concernés | — |
| Chronologie | Actions et heures |
| Notifications | Qui, quand (client, CNIL, autres) |
| Cause racine | — |
| Actions correctives | Référence au registre des risques |
| Clôture | Date, responsable |

## 8. Exercice

Un exercice sur table par an (par exemple : secret d'administration publié sur
le dépôt public), consigné dans `preuves/`. **À produire** : le premier
exercice.
