# Politique de sécurité de l'information (PSSI) et politiques thématiques

| Version | Date | Propriétaire | Statut |
| --- | --- | --- | --- |
| 0.1 | 2026-12-11 | RSSI (à désigner) | Projet — à valider par la direction |

Exigences couvertes : clause 5.2, mesure 5.1 ; politiques thématiques des
mesures 5.15, 8.24, 8.13, 8.8, 8.25, 5.34, 5.19.

Chaque règle indique son **état** : *en place* (preuve citée), *partiel* ou
*à produire*. Une règle « à produire » est un engagement, pas une description
de l'existant.

---

## 1. Politique générale (PSSI)

### 1.1 Engagement de la direction

La direction de l'éditeur QualitOS s'engage à :

1. protéger la confidentialité, l'intégrité et la disponibilité des informations
   que ses clients lui confient, et des siennes ;
2. respecter les exigences légales (RGPD en premier lieu) et contractuelles
   applicables ;
3. fixer des objectifs de sécurité mesurables et les revoir chaque année ;
4. fournir les ressources nécessaires au SMSI ;
5. améliorer le SMSI de façon continue (audit interne, revue de direction).

**À produire** : signature de la direction et date d'approbation.

### 1.2 Objectifs de sécurité (clause 6.2)

Les objectifs chiffrés de `CLAUDE.md` (SLO 99,95 %, RTO < 1 h, RPO < 5 min) ne
sont **pas tenus** sur l'infrastructure actuelle, ce que
`docs/adr/0058-exploitation-de-la-production.md` reconnaît. Ils ne sont pas
repris ici. Objectifs proposés pour la première année (**à décider**) :

| Objectif | Indicateur | Cible proposée |
| --- | --- | --- |
| Aucune vulnérabilité Critique/Haute connue en exploitation | Exceptions `.trivyignore` échues | 0 |
| Sauvegardes restaurables | Tests de restauration consignés dans `preuves/` | 1 par trimestre |
| Accès privilégiés maîtrisés | Revue des comptes d'administration | 1 par semestre |
| Incidents traités | Incidents clos avec retour d'expérience | 100 % |
| Fournisseurs couverts | Sous-traitants avec accord de traitement signé | 100 % avant le premier client réel |

### 1.3 Rôles et responsabilités (clause 5.3, mesure 5.2)

| Rôle | Responsabilités | Titulaire |
| --- | --- | --- |
| Direction | Approuve la PSSI, accepte les risques résiduels, alloue les ressources, préside la revue de direction | **À décider** |
| RSSI | Tient le SMSI, l'analyse de risques et la DdA, pilote les incidents | **À désigner** |
| Référent protection des données | Registre des traitements de l'éditeur, DPA, demandes des personnes | **À désigner** |
| Responsable technique | Exploitation, sauvegardes, correctifs, accès privilégiés | **À décider** |
| Tout le personnel | Applique les politiques, signale les événements de sécurité (`06-plan-reponse-incidents.md`) | — |

Dans une équipe réduite, une même personne cumule plusieurs rôles. Le cumul
RSSI et responsable technique crée un conflit (contrôler ses propres accès) :
les mesures compensatoires sont décrites au risque R-09 de
`03-registre-risques.md`.

### 1.4 Application et sanctions

Toute dérogation à une règle est écrite, motivée, datée et bornée dans le
temps, sur le modèle des exceptions de `.trivyignore`. Le processus
disciplinaire (mesure 6.4) est **à produire**.

### 1.5 Revue

Revue annuelle de la PSSI et des politiques thématiques, et après tout incident
significatif ou changement d'hébergement.

---

## 2. Politique de contrôle d'accès (mesures 5.15 à 5.18, 8.2 à 8.5)

| Règle | État | Preuve |
| --- | --- | --- |
| Le client (`tenant_id`) est lu du jeton validé, jamais du corps de la requête | En place | `docs/adr/0001-multi-tenant-via-jwt-claim.md`, `CLAUDE.md` §18.2 #2 |
| Isolation des clients en base par Row-Level Security, rôle applicatif non superutilisateur | En place | `docs/adr/0086-isoler-les-clients-dans-la-base.md` |
| Droits accordés par rôle et par client ; autorisation décidée avant la lecture du corps | En place | `docs/adr/0078-les-droits-se-reglent-par-client.md`, `docs/adr/0065-autorisation-decidee-avant-la-lecture-du-corps.md` |
| Second facteur (TOTP) obligatoire pour `super_admin` et `admin_tenant` | En place | `infra/keycloak/realm-export.json` (`CONFIGURE_TOTP`) |
| Ré-authentification renforcée pour les actes sensibles | En place | `apps/api-quality-engine/src/main/java/com/openlab/qualitos/quality/common/StepUpGuard.java` |
| Désactiver un compte ferme ses sessions | En place | `docs/adr/0126-desactiver-n-est-pas-revoquer.md` |
| Un cabinet partenaire n'accède qu'avec l'accord du client, pour une durée bornée | En place | `docs/adr/0106-cabinets-partenaires.md` |
| Second facteur pour tous les utilisateurs, imposable par le client | **À décider** | — |
| Revue semestrielle des comptes et des droits, consignée dans `preuves/` | **À produire** | — |
| Accès privilégiés à l'infrastructure (SSH, `kubectl`, `psql`) nominatifs, par clé, tracés ; fin de l'accès `root` direct | **À produire** | Aujourd'hui accès `root` direct, non tracé (R-06) |
| Accès du support de l'éditeur aux données d'un client seulement avec l'accord écrit du client (« bris de glace »), journalisé | **À produire** | — |
| Comptes de démonstration désactivés dès qu'une donnée réelle entre en préproduction | **À produire** | — |
| Second facteur sur GitHub, l'hébergeur, OVH et les fournisseurs d'IA pour tout compte de l'éditeur | **À produire** (à attester) | — |

## 3. Politique de cryptographie et de gestion des clés (mesure 8.24)

| Règle | État | Preuve |
| --- | --- | --- |
| TLS sur toute connexion exposée à Internet, certificats Let's Encrypt via `cert-manager` | En place | `infra/k8s/qualitos/values-preprod.yaml` (`cluster-issuer`) |
| TLS 1.2 minimum | En place, vérifié le 2026-12-24 sur le site et la préproduction ; réglage porté par l'ingress partagé du nœud, non configuré dans le dépôt | `docs/smsi/preuves/2026-12-24-tls-et-en-tetes.md` |
| Secrets relisibles (mots de passe SMTP des clients) chiffrés en AES-256-GCM | En place | `apps/api-core/src/main/java/com/openlab/qualitos/core/secret/AesGcmSecretCipher.java`, `docs/adr/0127-chaque-organisation-parametre-sa-messagerie.md` |
| Mots de passe et clés d'API jamais stockés en clair (Keycloak, bcrypt) | En place | `docs/adr/0127-chaque-organisation-parametre-sa-messagerie.md` |
| Inventaire des algorithmes (CBOM) tenu à jour | En place | `docs/security/cbom.md` |
| Aucun secret dans le dépôt ; détection gitleaks en CI | En place | `docs/runbooks/secrets-hygiene.md`, `.github/workflows/ci.yml` |
| Chiffrement au repos des volumes (PostgreSQL, MinIO) et des sauvegardes | **À produire** (R-02) | Volumes `local-path` sans chiffrement constaté |
| Clés de chiffrement hors de la configuration applicative (KMS ou Vault) | **À décider** | — |
| Rotation des clés : procédure écrite, périodicité | **À produire** | — |
| TLS hybride post-quantique | Disponible, inactif | `docs/adr/0015-hybrid-pq-tls.md` |

## 4. Politique de sauvegarde (mesure 8.13)

| Règle | État | Preuve |
| --- | --- | --- |
| Vidage quotidien des bases (`pg_dump -Fc`) à 02h00 UTC, plus les rôles globaux | En place | `infra/k8s/deps/60-backup.yaml` |
| Rétention de 14 jours | En place | `infra/k8s/deps/60-backup.yaml` |
| Vidage de sûreté avant chaque mise à jour | En place | `docs/adr/0058-exploitation-de-la-production.md`, `docs/runbooks/sauvegarde-et-restauration.md` |
| **Tests de restauration périodiques**, au moins un par trimestre, sur une base jetable ; chaque test donne un compte rendu dans `docs/smsi/preuves/` | Règle adoptée ; dernier test : 2026-12-11, conforme (`preuves/2026-12-11-test-restauration.md`) | `preuves/README.md` |
| **Copie hors serveur** des vidages et des pièces jointes | **À décider** : la direction a écarté S3 et reporté le choix d'un autre moyen (« plus tard »). Risque accepté temporairement (R-01) | Outillage existant : `infra/k8s/deps/61-backup-offsite.yaml`, `docs/adr/0085-un-paquet-hors-ligne-signe-et-une-copie-hors-serveur.md` |
| Sauvegarde des pièces jointes (MinIO) | **À produire** | Absentes des vidages (`docs/runbooks/sauvegarde-et-restauration.md`) |
| Base vectorielle (Qdrant) | Non sauvegardée : se reconstruit par réindexation | `docs/runbooks/sauvegarde-et-restauration.md` |
| Chiffrement des vidages | **À produire** | — |
| Alerte en cas d'échec d'une sauvegarde | **À produire** | — |

Les vidages vivent aujourd'hui **sur le disque du nœud qu'ils protègent** : ils
couvrent une erreur logique, pas la perte du nœud ni un rançongiciel
(`docs/adr/0058-exploitation-de-la-production.md`, « Limites reconnues »).

## 5. Politique de gestion des vulnérabilités (mesures 8.8, 5.7)

| Règle | État | Preuve |
| --- | --- | --- |
| Aucune dépendance avec CVE Critique ou Haute ne franchit la CI | En place | `CLAUDE.md` §18.2 #1 ; Trivy, OWASP Dependency-Check dans `.github/workflows/ci.yml` et `.github/workflows/cd-preprod.yml` |
| Analyse statique bloquante (Semgrep) | En place | `.github/workflows/ci.yml` |
| Test dynamique (OWASP ZAP) en CI | En place | `docs/adr/0039-dast-owasp-zap-ci.md` |
| Toute exception est motivée, datée et revue à échéance ; une exception échue est soit levée, soit reconduite par écrit | En place : aucune exception ouverte ; `CVE-2026-111943`, échue le 2026-11-21, retirée après la revue écrite du 2026-12-14 | `.trivyignore` |
| Délais de correction : Critique 7 jours, Haute 30 jours, Moyenne 90 jours | **À décider** (valeurs proposées) | — |
| Test d'intrusion externe annuel (web, API, isolation entre clients, Keycloak) | **À produire** | `docs/ROADMAP-vers-100.md` |
| Point de contact pour la divulgation : `security.txt` (`contact@qualitos.fr`) | En place, en ligne (vérifié le 2026-12-24) | `apps/site/.well-known/security.txt` |
| Veille (avis CERT-FR, éditeurs des composants) | **À produire** | — |

## 6. Politique de développement sécurisé (mesures 8.25 à 8.29, 8.32)

| Règle | État | Preuve |
| --- | --- | --- |
| Règles non négociables de développement (secrets, `tenant_id`, passerelle IA, MFA des actions critiques) | En place | `CLAUDE.md` §18.2 |
| Architecture en couches, décisions tracées par ADR | En place | `CLAUDE.md` §18.3, `docs/adr/` |
| Modèles de menace par surface exposée | Partiel (4 surfaces) | `docs/security/threat-model-*.md` |
| Toute modification passe par une demande de fusion et une CI verte | En place | `.github/workflows/ci.yml` |
| Revue par une seconde personne avant fusion | **Non démontrable** (une seule personne fusionne) ; mesure compensatoire au risque R-09 | — |
| Images de base minimales, épinglées par empreinte | En place | `docs/adr/0047-base-python-chainguard.md`, Dockerfiles |
| Images signées (Cosign) et SBOM à la publication | En place pour les versions publiées | `.github/workflows/release.yml` |
| Signature des images de préproduction et vérification au déploiement | **À produire** | `.github/workflows/cd-preprod.yml` (Trivy, pas de Cosign) |
| Aucune donnée réelle dans les environnements de test | En place (jeux de recette seulement) ; règle à maintenir à l'arrivée des clients | — |

## 7. Politique d'usage de l'IA et des données des clients (mesures 5.34, 8.11, 8.12)

| Règle | État | Preuve |
| --- | --- | --- |
| Tout appel à un modèle passe par la passerelle `ai-service` (journalisation, redaction des données personnelles) | En place | `CLAUDE.md` §18.2 #4 |
| Données personnelles masquées par Presidio avant tout appel à un modèle | En place | `apps/ai-service/infrastructure/guardrails/presidio_pii_filter.py` |
| Fournisseur d'IA choisi **par client**, sans repli silencieux, échec fermé | En place | `docs/adr/0102-routage-ia-par-tenant.md` |
| Seuls les hôtes de fournisseurs autorisés sont joignables par la passerelle | En place | `apps/ai-service/infrastructure/providers/_allowlist.py` |
| Défaut de la préproduction : modèle local (Ollama), aucune donnée ne sort | En place | `infra/k8s/qualitos/values-preprod.yaml` (`AI_DEFAULT_PROVIDER: ollama`) |
| Débit, quota et taille des requêtes bornés par client | En place | `docs/adr/0017-ai-guardrails-llm-dos.md` |
| Les données des clients ne servent pas à entraîner des modèles ; engagement contractuel | **À produire** : clause du DPA en cours de rédaction (docs/contrats/) ; vérifier les conditions de chaque fournisseur | — |
| Durée de conservation des journaux de requêtes (redactées) | **À décider** | `apps/ai-service/infrastructure/persistence/json_prompt_audit_logger.py` |

## 8. Politique fournisseurs (mesures 5.19 à 5.23)

| Règle | État |
| --- | --- |
| Liste des fournisseurs et sous-traitants ultérieurs tenue à jour et publiée aux clients | Projet : `05-sous-traitants.md` |
| Accord de traitement (art. 28 RGPD) avec chaque sous-traitant ultérieur | **À produire** |
| Données des clients hébergées dans l'Union européenne ; tout transfert hors UE encadré (CCT ou cadre UE-États-Unis) | Hébergement en Allemagne ; transferts à confirmer par fournisseur (`05-sous-traitants.md`) |
| Attestations de sécurité obtenues et revues chaque année (ISO 27001 ou équivalent) | **À produire** |
| Information préalable des clients avant tout nouveau sous-traitant ultérieur | **À produire** (clause du DPA, docs/contrats/) |
| Plan de sortie pour l'hébergeur (réversibilité) | **À produire** ; l'édition on-premise montre que le déploiement est reproductible hors de l'hébergeur actuel (`docs/adr/0083-installer-chez-un-client-avec-le-meme-chemin-que-le-saas.md`) |

---

## 9. Politiques à produire ensuite

Hors du présent lot, **à produire** : classification et marquage de
l'information (5.12, 5.13), journalisation et conservation des journaux (8.15),
postes de travail et télétravail (6.7, 7.9, 8.1), charte d'usage (5.10),
documents RH (6.1 à 6.6).
