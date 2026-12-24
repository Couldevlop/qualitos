# Registre des risques (clauses 6.1.2, 6.1.3, 8.2, 8.3)

| Version | Date | Propriétaire | Statut |
| --- | --- | --- | --- |
| 0.1 | 2026-12-11 | RSSI (à désigner) | Projet — à valider par la direction |

Registre initial, établi selon `02-methode-analyse-risques.md`. Gravité (G),
vraisemblance (V) et niveau (N = G × V) sont des **propositions** du RSSI, à
valider par la direction. Les mesures renvoient à l'annexe A
(`04-declaration-applicabilite.md`).

Contexte : aucune production, préproduction sans donnée réelle de client. Les
gravités sont cotées **pour le jour où des données réelles entreront** : c'est
ce que les clients demandent, et c'est ce qui doit être traité avant.

## 1. Synthèse

| ID | Risque | G | V | N | Décision |
| --- | --- | --- | --- | --- | --- |
| R-01 | Perte des données et des sauvegardes avec le nœud (sauvegardes sur le même disque) | 4 | 3 | 12 | **Accepté temporairement** (décision « plus tard » de la direction), revue au 2027-03-11 (date à valider) |
| R-02 | Lecture des données en clair sur disque ou sur un vidage (pas de chiffrement au repos) | 4 | 2 | 8 | Réduire |
| R-03 | Indisponibilité ou compromission par le nœud unique partagé avec d'autres projets | 3 | 3 | 9 | Réduire |
| R-04 | Reconnaissance facilitée par le dépôt public (runbooks, hôte, mode opératoire) | 3 | 4 | 12 | Réduire — **à décider** par la direction |
| R-05 | Perte des pièces jointes et preuves (MinIO) et de l'index vectoriel (Qdrant), absents des sauvegardes | 4 | 2 | 8 | Réduire |
| R-06 | Accès `root`, `kubectl` et `psql` non nominatifs et non tracés, hors de la piste d'audit | 4 | 3 | 12 | Réduire |
| R-07 | Données d'un client conservées après la fin du contrat (pas de purge) | 3 | 4 | 12 | Réduire |
| R-08 | Sous-traitants sans accord de traitement ; transferts hors UE non encadrés | 3 | 4 | 12 | Réduire |
| R-09 | Une seule personne développe, fusionne, déploie et administre (séparation des tâches) | 4 | 2 | 8 | Réduire + mesures compensatoires |
| R-10 | Incident non détecté ou mal géré (pas de plan, pas de supervision active en préprod) | 4 | 3 | 12 | Réduire |
| R-11 | Vulnérabilité connue tolérée au-delà de sa date de revue | 2 | 3 | 6 | Réduire |
| R-12 | Journaux techniques perdus au redémarrage des pods (pas de centralisation) | 3 | 3 | 9 | Réduire |
| R-13 | Image altérée déployée en préproduction (pas de signature vérifiée au tirage) | 4 | 1 | 4 | Réduire (priorité basse) |
| R-14 | Faille d'isolation entre clients non détectée (aucun test d'intrusion externe) | 4 | 2 | 8 | Réduire |
| R-15 | Garanties de l'hébergeur non démontrables (attestation non obtenue, centre de données inconnu) | 3 | 3 | 9 | Réduire |
| R-16 | Prise de compte (comptes de démonstration actifs, second facteur non imposé à tous) | 3 | 3 | 9 | Réduire |
| R-17 | Compromission d'un poste de l'équipe (chiffrement, MFA, mises à jour non attestés) | 4 | 2 | 8 | Réduire |
| R-18 | Exfiltration depuis un pod compromis (pas de filtrage réseau sortant) | 3 | 2 | 6 | Réduire |

## 2. Détail et plan de traitement

### R-01 — Sauvegardes sur le disque qu'elles protègent

- **Constat** : vidages quotidiens et vidages de sûreté sur le PVC
  `postgres-backups` du nœud (`infra/k8s/deps/60-backup.yaml`). Ils ne survivent
  ni à la perte du nœud ni à un rançongiciel
  (`docs/adr/0058-exploitation-de-la-production.md`, « Limites reconnues »).
- **Décisions de la direction** : pas de copie sur S3 (2026-10-10) ; choix
  d'un autre moyen de copie hors serveur reporté (« plus tard »).
- **Acceptation temporaire** : justifiée tant que la préproduction ne contient
  que des jeux de recette. Gravité 4 : la méthode exige une mesure
  compensatoire ; celle **proposée (à valider)** est que ce risque devienne
  bloquant pour l'entrée de la première donnée réelle de client.
- **Date de revue** : 2027-03-11, ou avant toute donnée réelle (**à valider**).
- **Mesures possibles (à décider)** : montage distant via `QOS_BACKUP_DIR`, copie
  chiffrée vers un second serveur ou un autre fournisseur ; l'outillage
  `infra/k8s/deps/61-backup-offsite.yaml` existe.
- **Annexe A** : 8.13, 5.30. **Propriétaire** : direction.

### R-02 — Pas de chiffrement au repos

- **Constat** : volumes `local-path` sans chiffrement constaté ; vidages non
  chiffrés. Seuls les secrets relisibles sont chiffrés (AES-256-GCM).
- **Traitement** : chiffrement des volumes (côté hébergeur ou LUKS), vidages
  chiffrés, clés hors de la configuration. **Annexe A** : 8.24.
- **Propriétaire** : responsable technique. **Échéance** : avant toute donnée
  réelle (**à décider**).

### R-03 — Nœud unique partagé

- **Constat** : un seul nœud k3s, partagé avec d'autres projets de l'éditeur,
  même contrôleur d'ingress ; disque à 80 % et OOM constatés
  (`docs/adr/0058-exploitation-de-la-production.md`).
- **Traitement** : environnement dédié à QualitOS, au moins deux nœuds pour
  une production (**à décider**). **Annexe A** : 8.6, 8.14, 8.22, 5.23.
- **Propriétaire** : direction.

### R-04 — Dépôt public

- **Constat** : le dépôt GitHub est public ; des runbooks y décrivent l'hôte,
  l'accès administrateur et le mode opératoire. Les documents de ce dossier
  (registre des risques, FAQ) y sont publiés aussi.
- **Traitement** : rendre le dépôt privé, ou sortir les documents
  d'exploitation et du SMSI de la version publique. **À décider** par la
  direction (action du propriétaire du dépôt). **Annexe A** : 8.4, 5.10, 5.12.

### R-05 — Pièces jointes et index vectoriel non sauvegardés

- **Constat** : MinIO et Qdrant ne sont pas dans les vidages
  (`docs/runbooks/sauvegarde-et-restauration.md`) ; ce runbook indique que
  Qdrant se reconstruit par réindexation.
- **Traitement** : inclure MinIO dans la sauvegarde ; éprouver une
  réindexation de Qdrant. **Annexe A** : 8.13.
- **Propriétaire** : responsable technique.

### R-06 — Accès privilégiés non tracés

- **Constat** : administration par SSH `root` direct ; `kubectl` et `psql`
  depuis le nœud. Ces accès contournent la piste d'audit
  (`docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md`).
- **Traitement** : comptes nominatifs par clé, fin du `root` direct, accès par
  VPN ou bastion, journal des sessions conservé hors du nœud.
  **Annexe A** : 8.2, 8.18, 8.15. **Propriétaire** : responsable technique.

### R-07 — Pas de purge en fin de contrat

- **Constat** : `TenantService.deactivate` désactive sans effacer
  (`apps/api-core/src/main/java/com/openlab/qualitos/core/tenant/TenantService.java`) ;
  le module `retention` tient un registre de règles mais n'efface rien
  (`apps/api-quality-engine/src/main/java/com/openlab/qualitos/quality/retention/application/RetentionRuleService.java`).
- **Traitement en cours** (ADR 0163, non encore en production) : export complet
  d'un client dans une archive ZIP signée, puis effacement, pas avant trente
  jours, des trois bases, du stockage objet, des comptes Keycloak et de la
  collection vectorielle, avec certificat d'effacement signé et ancré
  (`apps/api-core/src/main/java/com/openlab/qualitos/core/offboarding/`). Restent :
  les factures et le profil de facturation (conservation légale), le journal de
  la plateforme, et les sauvegardes jusqu'à seize jours après l'effacement
  (rotation `find -mtime +14`, `infra/k8s/deps/60-backup.yaml`). **Annexe A** : 8.10, 5.33.
- **Propriétaire** : responsable technique.

### R-08 — Sous-traitants non contractualisés

- **Constat** : aucun accord de traitement constaté avec l'hébergeur, GitHub,
  OVH, Mistral ou Anthropic ; transferts hors UE non encadrés (voir
  `05-sous-traitants.md`).
- **Traitement** : DPA client (en cours de rédaction, docs/contrats/),
  accords avec chaque fournisseur, liste publiée. **Annexe A** : 5.19, 5.20,
  5.34. **Propriétaire** : direction.

### R-09 — Séparation des tâches

- **Constat** : une seule personne développe, fusionne, déploie et détient
  l'accès `root` ; la revue par deux pairs de `CLAUDE.md` §14.1 n'est pas
  démontrable.
- **Mesures compensatoires** (en place) : CI bloquante sur toute fusion
  (tests, Semgrep, Trivy, gitleaks, ZAP) ; déploiement uniquement d'images
  `main-<sha>` passées par la CI, tiré par le cluster (`infra/k8s/auto-deploy.sh`) ;
  ADR pour toute décision structurante ; piste d'audit en ajout seul garantie
  par déclencheur en base.
- **Mesures à produire** : revue par une seconde personne pour les fusions
  sensibles (sécurité, infrastructure) ; revue a posteriori des accès
  privilégiés par une personne distincte. **Annexe A** : 5.3, 8.32.
- **Propriétaire** : direction.

### R-10 — Incidents non détectés ou mal gérés

- **Constat** : pas de plan avant ce dossier ; supervision (Prometheus,
  alertes) disponible en développement seulement (`docs/runbooks/observability.md`).
- **Traitement** : `06-plan-reponse-incidents.md` ; activer la supervision et
  les alertes en préproduction ; registre des incidents.
  **Annexe A** : 5.24 à 5.27, 8.16.

### R-11 — Exception de vulnérabilité échue

- **Constat** : l'entrée `CVE-2026-111943` de `.trivyignore`, échue le
  2026-11-21, a été retirée après la revue écrite du 2026-12-14 ; aucune
  exception n'est ouverte. Reste : `ai-vision-5s` et l'inférence edge gardent la
  base concernée (Python 3.14) et aucun scan d'image ne les couvre.
- **Traitement** : relever leur base dès qu'onnxruntime le permet ; les ajouter
  aux scans d'image.
- **Annexe A** : 8.8, 5.36.

### R-12 à R-18

Traitements : centralisation et conservation des journaux (R-12, 8.15) ;
signature Cosign des images de préproduction et vérification au tirage (R-13,
8.19, 5.21) ; test d'intrusion externe (R-14, 5.35, 8.29) ; attestation de
l'hébergeur et nom du centre de données (R-15, 5.23, 7.x) ; second facteur
pour tous et fin des comptes de démonstration avant toute donnée réelle (R-16,
5.17, 8.5) ; règles des postes : chiffrement disque, MFA, mises à jour (R-17,
8.1, 7.9) ; NetworkPolicies de sortie (R-18, 8.20, 8.12). Propriétaires et
échéances : **à décider**.

## 3. Risques acceptés

| ID | Acceptation | Par | Date | Revue |
| --- | --- | --- | --- | --- |
| R-01 | Temporaire, tant que la préproduction ne contient que des jeux de recette | Direction | **À produire** (signature) | 2027-03-11 (à valider) |
