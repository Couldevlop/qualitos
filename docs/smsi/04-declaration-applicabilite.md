# Déclaration d'applicabilité — ISO/IEC 27001:2022, annexe A (clause 6.1.3 d)

| Version | Date | Propriétaire | Statut |
| --- | --- | --- | --- |
| 0.1 | 2026-12-11 | RSSI (à désigner) | Projet — à valider par la direction |

**Intitulés des mesures** : traduits et abrégés, **approximatifs, à vérifier sur
le texte de la norme** (titres officiels en anglais).

**États** : *En place* (preuve dans le dépôt) · *Partiel* · *Absent* ·
*Hérité* (assuré par l'hébergeur, attestation à obtenir).

**Justification d'inclusion** : sauf mention contraire, une mesure est
applicable parce qu'elle traite un risque de `03-registre-risques.md` ou une
exigence légale ou contractuelle (RGPD art. 28 et 32, attentes des clients).

Hébergement : Hetzner, Allemagne (déclaration de la direction ; centre de
données **à préciser**). Aucune certification de l'hébergeur n'est affirmée
ici : **attestation à obtenir**.

Décompte : 37 mesures organisationnelles, 8 liées aux personnes, 14 physiques,
34 technologiques, soit 93. Applicables : 93 ; aucune exclusion à ce jour.
Deux mesures sont applicables avec un objet aujourd'hui limité (8.30, 8.23) :
voir leur ligne.

## 5. Mesures organisationnelles

| Mesure | Appl. | État | Preuve | Action prévue |
| --- | --- | --- | --- | --- |
| 5.1 Politiques de sécurité de l'information | Oui | Partiel | `docs/smsi/01-politique-securite.md` (projet), `CLAUDE.md` §18.2 | Approbation par la direction |
| 5.2 Rôles et responsabilités SSI | Oui | Absent | `docs/smsi/01-politique-securite.md` §1.3 | Désigner RSSI et référent données |
| 5.3 Séparation des tâches | Oui | Partiel | Rôles applicatifs séparés (`docs/adr/0020-role-authorization-matrix.md`, `docs/adr/0078-les-droits-se-reglent-par-client.md`) ; R-09 | Mesures compensatoires R-09 |
| 5.4 Responsabilités de la direction | Oui | Absent | — | Engagement signé, revue de direction |
| 5.5 Relations avec les autorités | Oui | Partiel | `docs/smsi/06-plan-reponse-incidents.md` (CNIL, CERT-FR) | Valider le plan |
| 5.6 Relations avec des groupes d'intérêt | Oui | Absent | — | Abonnement aux avis CERT-FR, communauté sectorielle |
| 5.7 Renseignement sur les menaces | Oui | Partiel | Bases CVE via Trivy et OWASP DC ; `docs/security/threat-model-*.md` | Veille formalisée |
| 5.8 Sécurité dans la gestion de projet | Oui | Partiel | ADR systématiques, modèles de menace, `CLAUDE.md` §20 | Exigence SSI par fonctionnalité |
| 5.9 Inventaire des informations et actifs | Oui | Partiel | `docs/security/cbom.md`, SBOM à la publication (`.github/workflows/release.yml`), `docs/smsi/02-methode-analyse-risques.md` §2 | Inventaire complet avec propriétaires |
| 5.10 Utilisation correcte des actifs | Oui | Absent | — | Charte d'usage ; R-04 |
| 5.11 Restitution des actifs | Oui | Absent | — | Procédure de départ |
| 5.12 Classification de l'information | Oui | Absent | — | Schéma Public / Interne / Confidentiel client |
| 5.13 Marquage de l'information | Oui | Absent | — | Après 5.12 |
| 5.14 Transfert de l'information | Oui | Partiel | TLS à l'ingress ; export scellé du journal (`docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md`) ; paquet hors ligne signé (`docs/adr/0085-un-paquet-hors-ligne-signe-et-une-copie-hors-serveur.md`) | Règles écrites ; clauses DPA (docs/contrats/) |
| 5.15 Contrôle d'accès | Oui | En place (technique) | `docs/adr/0001-multi-tenant-via-jwt-claim.md`, `docs/adr/0065-autorisation-decidee-avant-la-lecture-du-corps.md`, `docs/adr/0081-chacun-voit-ce-qui-le-concerne-ou-tout.md` | Politique approuvée (`01-politique-securite.md` §2) |
| 5.16 Gestion des identités | Oui | En place | Keycloak, `docs/adr/0079-les-comptes-naissent-dans-le-client-du-jeton.md`, `docs/adr/0091-annuaire-en-lecture-restreinte.md` | Revue périodique des comptes |
| 5.17 Informations d'authentification | Oui | Partiel | `infra/keycloak/realm-export.json` (TOTP administrateurs) | MFA pour tous ; fin des comptes de démonstration (R-16) |
| 5.18 Droits d'accès | Oui | En place | `docs/adr/0126-desactiver-n-est-pas-revoquer.md`, `docs/adr/0106-cabinets-partenaires.md` | Revue semestrielle consignée |
| 5.19 SSI dans les relations fournisseurs | Oui | Partiel | `docs/smsi/05-sous-traitants.md`, `01-politique-securite.md` §8 | Valider la politique |
| 5.20 SSI dans les accords fournisseurs | Oui | Absent | — | DPA avec chaque sous-traitant (R-08) |
| 5.21 Chaîne d'approvisionnement TIC | Oui | Partiel | Actions CI épinglées, images Chainguard (`docs/adr/0047-base-python-chainguard.md`), Trivy bloquant | Cosign en préprod (R-13) |
| 5.22 Surveillance des services fournisseurs | Oui | Absent | — | Revue annuelle des attestations |
| 5.23 SSI des services cloud | Oui | Absent | Hébergeur nommé (Hetzner, Allemagne) | Attestation, centre de données, plan de sortie (R-15) |
| 5.24 Planification de la gestion des incidents | Oui | Partiel | `docs/smsi/06-plan-reponse-incidents.md` (projet) | Valider, exercer |
| 5.25 Évaluation des événements | Oui | Partiel | Grille de qualification du plan ; règles Prometheus en développement (`infra/observability/rules`) | Supervision en préprod (R-10) |
| 5.26 Réponse aux incidents | Oui | Partiel | Plan ; `docs/runbooks/secrets-hygiene.md` (fuite de secret) | Exercice annuel |
| 5.27 Retour d'expérience | Oui | Partiel | Les ADR racontent les incidents (ex. `docs/adr/0058-exploitation-de-la-production.md`) | Registre des incidents dans `preuves/` |
| 5.28 Collecte de preuves | Oui | Partiel | Journal chaîné en ajout seul, export scellé (`docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md`) | Procédure de conservation des preuves |
| 5.29 SSI pendant une perturbation | Oui | Absent | — | PCA |
| 5.30 Préparation des TIC pour la continuité | Oui | Absent | Vidage avant mise à jour (`docs/adr/0058-exploitation-de-la-production.md`) | PRA, RTO/RPO réalistes (R-01, R-03) |
| 5.31 Exigences légales et contractuelles | Oui | Partiel | — | Registre des exigences de l'éditeur |
| 5.32 Propriété intellectuelle | Oui | Partiel | `docs/adr/0046-corpus-rag-sources-licencees.md` | Suivi des licences des dépendances ; R-04 |
| 5.33 Protection des enregistrements | Oui | Partiel | Journal non modifiable par déclencheur (`docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md`) | Durées de conservation ; sauvegarde MinIO (R-05) |
| 5.34 Vie privée et protection des DCP | Oui | Partiel | `apps/ai-service/infrastructure/guardrails/presidio_pii_filter.py`, `Sha256SubjectIdentifierHasher` | Registre des traitements de l'éditeur, DPA (R-08) |
| 5.35 Revue indépendante de la SSI | Oui | Absent | DAST automatisé (`docs/adr/0039-dast-owasp-zap-ci.md`) | Test d'intrusion, audit interne (R-14) |
| 5.36 Conformité aux politiques | Oui | Partiel | Règles CI bloquantes (`.github/workflows/ci.yml`) | Contrôle annuel ; revue de `.trivyignore` (R-11) |
| 5.37 Procédures d'exploitation documentées | Oui | Partiel | `docs/runbooks/` | Revue annuelle ; notes « pas de production » posées le 2026-12-11 |

## 6. Mesures liées aux personnes

| Mesure | Appl. | État | Preuve | Action prévue |
| --- | --- | --- | --- | --- |
| 6.1 Sélection des candidats | Oui | Absent | — | Vérifications proportionnées à l'embauche |
| 6.2 Termes et conditions d'emploi | Oui | Absent | — | Clauses SSI dans les contrats |
| 6.3 Sensibilisation et formation SSI | Oui | Absent | — | Session annuelle tracée |
| 6.4 Processus disciplinaire | Oui | Absent | — | À rédiger |
| 6.5 Responsabilités après la fin du contrat | Oui | Absent | — | Clauses de confidentialité post-contrat |
| 6.6 Accords de confidentialité | Oui | Absent | — | NDA personnel, prestataires, consultants des cabinets (docs/contrats/) |
| 6.7 Travail à distance | Oui | Absent | — | Règles du télétravail (R-17) |
| 6.8 Signalement des événements de sécurité | Oui | Partiel | `apps/site/.well-known/security.txt`, `docs/smsi/06-plan-reponse-incidents.md` | Canal interne |

## 7. Mesures physiques

Les locaux de l'éditeur n'hébergent aucun serveur. Les mesures relatives aux
centres de données sont **applicables et héritées** de l'hébergeur : la preuve
attendue est son attestation (**à obtenir**), référencée sous 5.23.

| Mesure | Appl. | État | Preuve | Action prévue |
| --- | --- | --- | --- | --- |
| 7.1 Périmètres de sécurité physique | Oui | Hérité | — | Attestation hébergeur |
| 7.2 Contrôles d'entrée physiques | Oui | Hérité | — | Attestation hébergeur |
| 7.3 Sécurisation des bureaux et installations | Oui | Hérité (centre de données) ; bureaux : absent | — | Attestation ; règle pour les bureaux |
| 7.4 Surveillance de la sécurité physique | Oui | Hérité | — | Attestation hébergeur |
| 7.5 Menaces physiques et environnementales | Oui | Hérité | — | Attestation hébergeur |
| 7.6 Travail dans les zones sécurisées | Oui | Hérité | — | Attestation hébergeur |
| 7.7 Bureau propre et écran verrouillé | Oui | Absent | — | Règle des postes |
| 7.8 Emplacement et protection du matériel | Oui | Hérité | — | Attestation hébergeur |
| 7.9 Sécurité des actifs hors des locaux | Oui | Absent | — | Chiffrement disque des portables (R-17) |
| 7.10 Supports de stockage | Oui | Absent | — | Règle pour les vidages copiés en local et les supports amovibles |
| 7.11 Services supports | Oui | Hérité | — | Attestation hébergeur |
| 7.12 Sécurité du câblage | Oui | Hérité | — | Attestation hébergeur |
| 7.13 Maintenance du matériel | Oui | Hérité | — | Attestation hébergeur |
| 7.14 Mise au rebut ou réutilisation sécurisée | Oui | Hérité (disques serveur) ; postes : absent | — | Attestation d'effacement ; règle des postes |

## 8. Mesures technologiques

| Mesure | Appl. | État | Preuve | Action prévue |
| --- | --- | --- | --- | --- |
| 8.1 Terminaux des utilisateurs | Oui | Absent | — | Règles des postes (R-17) |
| 8.2 Droits d'accès privilégiés | Oui | Partiel | MFA `super_admin` (`infra/keycloak/realm-export.json`) | Fin du `root` direct, bastion (R-06) |
| 8.3 Restriction d'accès à l'information | Oui | En place | `docs/adr/0086-isoler-les-clients-dans-la-base.md` | Phase 2 de la RLS |
| 8.4 Accès au code source | Oui | Partiel | Branches, demandes de fusion, CI | Dépôt public : **à décider** (R-04) |
| 8.5 Authentification sécurisée | Oui | En place | Keycloak OIDC, anti-force-brute, `StepUpGuard.java` | MFA pour tous (R-16) |
| 8.6 Dimensionnement | Oui | Partiel | Tests k6 (`docs/adr/0040-perf-k6-slo-ci.md`) | Nœud dédié (R-03) |
| 8.7 Protection contre les logiciels malveillants | Oui | Partiel | Images minimales, WAF à l'ingress | Analyse des fichiers déposés dans la GED |
| 8.8 Gestion des vulnérabilités techniques | Oui | Partiel | Trivy, OWASP DC, Semgrep, ZAP ; `.trivyignore` | Délais de correction, test d'intrusion (R-11, R-14) |
| 8.9 Gestion de configuration | Oui | Partiel | Chart Helm et valeurs par environnement (`infra/k8s/qualitos/`) | Réglages Keycloak manuels à reverser au dépôt ; référentiel de durcissement |
| 8.10 Suppression de l'information | Oui | Absent | `TenantService.java` (désactivation seule) | Purge certifiée (R-07) |
| 8.11 Masquage des données | Oui | Partiel | Presidio avant appel à un modèle | Masquage des exports si besoin |
| 8.12 Prévention des fuites de données | Oui | Partiel | Échec fermé (`docs/adr/0102-routage-ia-par-tenant.md`), `apps/ai-service/infrastructure/providers/_allowlist.py`, gitleaks | Filtrage sortant (R-18) |
| 8.13 Sauvegarde de l'information | Oui | Partiel | `infra/k8s/deps/60-backup.yaml`, `docs/runbooks/sauvegarde-et-restauration.md`, `docs/smsi/preuves/` | Copie hors serveur **à décider** (R-01), MinIO (R-05) |
| 8.14 Redondance | Oui | Absent | — | Second nœud ou service managé (R-03) |
| 8.15 Journalisation | Oui | Partiel | `docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md`, `apps/ai-service/infrastructure/persistence/json_prompt_audit_logger.py` | Centralisation, durées (R-12) |
| 8.16 Activités de surveillance | Oui | Absent en préprod | `docs/runbooks/observability.md` (développement) | Activer `serviceMonitor`, alertes (R-10) |
| 8.17 Synchronisation des horloges | Oui | Hérité | — | NTP du nœud à vérifier |
| 8.18 Utilitaires à privilèges | Oui | Partiel | — | `kubectl`/`psql` nominatifs et tracés (R-06) |
| 8.19 Installation de logiciels en exploitation | Oui | Partiel | Images `main-<sha>` passées par Trivy, `infra/k8s/auto-deploy.sh` | Vérification Cosign au tirage (R-13) |
| 8.20 Sécurité des réseaux | Oui | Partiel | `infra/k8s/qualitos/templates/networkpolicy.yaml` (entrant) | Règles de sortie (R-18) |
| 8.21 Sécurité des services réseau | Oui | Partiel | TLS, en-têtes de sécurité, WAF | Versions TLS à vérifier |
| 8.22 Cloisonnement des réseaux | Oui | Partiel | Espace de noms dédié + NetworkPolicies | Environnement dédié (R-03) |
| 8.23 Filtrage web | Oui (objet limité aux postes) | Absent | — | Règle des postes ; à réévaluer |
| 8.24 Utilisation de la cryptographie | Oui | Partiel | `AesGcmSecretCipher.java`, `docs/security/cbom.md` | Chiffrement au repos (R-02) |
| 8.25 Cycle de développement sécurisé | Oui | En place | `CLAUDE.md` §18, `.github/workflows/ci.yml` | Revue par un pair (R-09) |
| 8.26 Exigences de sécurité des applications | Oui | En place | `docs/security/owasp-checklist-p3.md` à `p5` | — |
| 8.27 Architecture et ingénierie sécurisées | Oui | En place | `CLAUDE.md` §18.3, ADR | — |
| 8.28 Codage sécurisé | Oui | En place | Semgrep bloquant (`.github/workflows/ci.yml`) | — |
| 8.29 Tests de sécurité | Oui | Partiel | `docs/adr/0039-dast-owasp-zap-ci.md`, `docs/adr/0042-chaos-engineering.md` | Test d'intrusion (R-14) |
| 8.30 Développement externalisé | Oui (objet limité) | Sans objet aujourd'hui | Aucun prestataire de développement | À réévaluer dès qu'un tiers ou un outil de génération de code produit du code livré |
| 8.31 Séparation des environnements | Oui | Partiel | Développement local, préprod dans `qualitos-preprod` | Production séparée à son ouverture |
| 8.32 Gestion des changements | Oui | Partiel | Demandes de fusion, CI unique, vidage avant mise à jour, `docs/runbooks/retour-arriere-production.md` | Approbation par un tiers (R-09) |
| 8.33 Informations de test | Oui | En place | Préproduction sans donnée réelle | Règle écrite avant le premier client |
| 8.34 Protection pendant les tests d'audit | Oui | Absent | — | Règles pour les tests d'intrusion et audits |
