# Déclaration d'applicabilité — ISO/IEC 27001:2022, annexe A (clause 6.1.3 d)

| Version | Date | Propriétaire | Statut |
| --- | --- | --- | --- |
| 0.1 | 2026-12-11 | RSSI (à désigner) | Projet — à valider par la direction |

**Intitulés des mesures** : traduits et abrégés, **approximatifs, à vérifier sur
le texte de la norme** (titres officiels en anglais).

**États** : *En place* (preuve dans le dépôt) · *Partiel* · *Absent* ·
*Hérité* (assuré par l'hébergeur, attestation à obtenir).

**Justification** : la colonne cite le risque traité (`R-xx` de
`03-registre-risques.md`), l'exigence légale ou contractuelle, ou la clause de
la norme qui rend la mesure applicable ; pour une exclusion, la raison.

Hébergement : Hetzner, Allemagne (déclaration de la direction ; centre de
données **à préciser**). Aucune certification de l'hébergeur n'est affirmée
ici : **attestation à obtenir**.

Décompte : 37 mesures organisationnelles, 8 liées aux personnes, 14 physiques,
34 technologiques, soit 93. Applicables : 92. Exclue : 8.30 (aucun
développement externalisé). La mesure 8.23 est applicable avec un objet
limité aux postes de l'équipe.

## 5. Mesures organisationnelles

| Mesure | Appl. | Justification | État | Preuve | Action prévue |
| --- | --- | --- | --- | --- | --- |
| 5.1 Politiques de sécurité de l'information | Oui | Clause 5.2 ; attentes clients | Partiel | `docs/smsi/01-politique-securite.md` (projet), `CLAUDE.md` §18.2 | Approbation par la direction |
| 5.2 Rôles et responsabilités SSI | Oui | Clause 5.3 | Absent | `docs/smsi/01-politique-securite.md` §1.3 | Désigner RSSI et référent données |
| 5.3 Séparation des tâches | Oui | R-09 | Partiel | Rôles applicatifs séparés (`docs/adr/0020-role-authorization-matrix.md`, `docs/adr/0078-les-droits-se-reglent-par-client.md`) ; R-09 | Mesures compensatoires R-09 |
| 5.4 Responsabilités de la direction | Oui | Clause 5.1 | Absent | — | Engagement signé, revue de direction |
| 5.5 Relations avec les autorités | Oui | RGPD art. 33 | Partiel | `docs/smsi/06-plan-reponse-incidents.md` (CNIL, CERT-FR) | Valider le plan |
| 5.6 Relations avec des groupes d'intérêt | Oui | R-10 | Absent | — | Abonnement aux avis CERT-FR, communauté sectorielle |
| 5.7 Renseignement sur les menaces | Oui | R-11, R-14 | Partiel | Bases CVE via Trivy et OWASP DC ; `docs/security/threat-model-*.md` | Veille formalisée |
| 5.8 Sécurité dans la gestion de projet | Oui | Clause 6.1 | Partiel | ADR systématiques, modèles de menace, `CLAUDE.md` §20 | Exigence SSI par fonctionnalité |
| 5.9 Inventaire des informations et actifs | Oui | Clause 6.1.2 (actifs) | Partiel | `docs/security/cbom.md`, SBOM à la publication (`.github/workflows/release.yml`), `docs/smsi/02-methode-analyse-risques.md` §2 | Inventaire complet avec propriétaires |
| 5.10 Utilisation correcte des actifs | Oui | R-04 | Absent | — | Charte d'usage ; R-04 |
| 5.11 Restitution des actifs | Oui | Départs du personnel | Absent | — | Procédure de départ |
| 5.12 Classification de l'information | Oui | R-04 ; données sensibles possibles chez les clients | Absent | — | Schéma Public / Interne / Confidentiel client |
| 5.13 Marquage de l'information | Oui | Suit 5.12 | Absent | — | Après 5.12 |
| 5.14 Transfert de l'information | Oui | RGPD art. 32 ; R-08 | Partiel | TLS à l'ingress ; export scellé du journal (`docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md`) ; paquet hors ligne signé (`docs/adr/0085-un-paquet-hors-ligne-signe-et-une-copie-hors-serveur.md`) | Règles écrites ; clauses DPA (docs/contrats/) |
| 5.15 Contrôle d'accès | Oui | Isolation entre clients ; RGPD art. 32 | En place (technique) | `docs/adr/0001-multi-tenant-via-jwt-claim.md`, `docs/adr/0065-autorisation-decidee-avant-la-lecture-du-corps.md`, `docs/adr/0081-chacun-voit-ce-qui-le-concerne-ou-tout.md` | Politique approuvée (`01-politique-securite.md` §2) |
| 5.16 Gestion des identités | Oui | RGPD art. 32 | En place | Keycloak, `docs/adr/0079-les-comptes-naissent-dans-le-client-du-jeton.md`, `docs/adr/0091-annuaire-en-lecture-restreinte.md` | Revue périodique des comptes |
| 5.17 Informations d'authentification | Oui | R-16 | Partiel | `infra/keycloak/realm-export.json` (TOTP administrateurs), `docs/adr/0159-second-facteur-des-consultants-et-echeance-des-auditeurs-externes.md` | MFA pour tous ; fin des comptes de démonstration (R-16) |
| 5.18 Droits d'accès | Oui | R-16 | En place | `docs/adr/0126-desactiver-n-est-pas-revoquer.md`, `docs/adr/0106-cabinets-partenaires.md` | Revue semestrielle consignée |
| 5.19 SSI dans les relations fournisseurs | Oui | R-08 ; RGPD art. 28 | Partiel | `docs/smsi/05-sous-traitants.md`, `01-politique-securite.md` §8 | Valider la politique |
| 5.20 SSI dans les accords fournisseurs | Oui | R-08 ; RGPD art. 28 | Absent | — | DPA avec chaque sous-traitant (R-08) |
| 5.21 Chaîne d'approvisionnement TIC | Oui | R-13 | Partiel | Actions CI épinglées, images Chainguard (`docs/adr/0047-base-python-chainguard.md`), Trivy bloquant | Cosign en préprod (R-13) |
| 5.22 Surveillance des services fournisseurs | Oui | R-08, R-15 | Absent | — | Revue annuelle des attestations |
| 5.23 SSI des services cloud | Oui | R-15, R-03 | Absent | Hébergeur nommé (Hetzner, Allemagne) | Attestation, centre de données, plan de sortie (R-15) |
| 5.24 Planification de la gestion des incidents | Oui | R-10 ; RGPD art. 33 | Partiel | `docs/smsi/06-plan-reponse-incidents.md` (projet) | Valider, exercer |
| 5.25 Évaluation des événements | Oui | R-10 | Partiel | Grille de qualification du plan ; règles Prometheus en développement (`infra/observability/rules`) | Supervision en préprod (R-10) |
| 5.26 Réponse aux incidents | Oui | R-10 | Partiel | Plan ; `docs/runbooks/secrets-hygiene.md` (fuite de secret) | Exercice annuel |
| 5.27 Retour d'expérience | Oui | R-10 | Partiel | Les ADR racontent les incidents (ex. `docs/adr/0058-exploitation-de-la-production.md`) | Registre des incidents dans `preuves/` |
| 5.28 Collecte de preuves | Oui | R-10 ; RGPD art. 33.5 | Partiel | Journal chaîné en ajout seul, export scellé (`docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md`) | Procédure de conservation des preuves |
| 5.29 SSI pendant une perturbation | Oui | R-01, R-03 | Absent | — | PCA |
| 5.30 Préparation des TIC pour la continuité | Oui | R-01, R-03 | Absent | Vidage avant mise à jour (`docs/adr/0058-exploitation-de-la-production.md`) | PRA, RTO/RPO réalistes (R-01, R-03) |
| 5.31 Exigences légales et contractuelles | Oui | RGPD ; contrats clients | Partiel | — | Registre des exigences de l'éditeur |
| 5.32 Propriété intellectuelle | Oui | Licences des dépendances et du corpus | Partiel | `docs/adr/0046-corpus-rag-sources-licencees.md` | Suivi des licences des dépendances ; R-04 |
| 5.33 Protection des enregistrements | Oui | R-05, R-07 | Partiel | Journal non modifiable par déclencheur (`docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md`) | Durées de conservation ; sauvegarde MinIO (R-05) |
| 5.34 Vie privée et protection des DCP | Oui | RGPD ; R-08 | Partiel | `apps/ai-service/infrastructure/guardrails/presidio_pii_filter.py`, `Sha256SubjectIdentifierHasher` | Registre des traitements de l'éditeur, DPA (R-08) |
| 5.35 Revue indépendante de la SSI | Oui | R-14 | Absent | DAST automatisé (`docs/adr/0039-dast-owasp-zap-ci.md`) | Test d'intrusion, audit interne (R-14) |
| 5.36 Conformité aux politiques | Oui | R-11 | Partiel | Règles CI bloquantes (`.github/workflows/ci.yml`) | Contrôle annuel |
| 5.37 Procédures d'exploitation documentées | Oui | R-06 ; exploitation | Partiel | `docs/runbooks/` | Revue annuelle ; notes « pas de production » posées le 2026-12-11 |

## 6. Mesures liées aux personnes

| Mesure | Appl. | Justification | État | Preuve | Action prévue |
| --- | --- | --- | --- | --- | --- |
| 6.1 Sélection des candidats | Oui | Accès aux données des clients | Absent | — | Vérifications proportionnées à l'embauche |
| 6.2 Termes et conditions d'emploi | Oui | Accès aux données des clients | Absent | — | Clauses SSI dans les contrats |
| 6.3 Sensibilisation et formation SSI | Oui | R-10, R-17 | Absent | — | Session annuelle tracée |
| 6.4 Processus disciplinaire | Oui | Application de la PSSI | Absent | — | À rédiger |
| 6.5 Responsabilités après la fin du contrat | Oui | RGPD art. 28.3 b (confidentialité) | Absent | — | Clauses de confidentialité post-contrat |
| 6.6 Accords de confidentialité | Oui | RGPD art. 28.3 b ; cabinets partenaires | Absent | — | NDA personnel, prestataires, consultants des cabinets (docs/contrats/) |
| 6.7 Travail à distance | Oui | R-17 | Absent | — | Règles du télétravail (R-17) |
| 6.8 Signalement des événements de sécurité | Oui | R-10 | Partiel | `apps/site/.well-known/security.txt` (en ligne, vérifié le 2026-12-24), `docs/smsi/06-plan-reponse-incidents.md` | Canal interne |

## 7. Mesures physiques

Les locaux de l'éditeur n'hébergent aucun serveur. Les mesures relatives aux
centres de données sont **applicables et héritées** de l'hébergeur : la preuve
attendue est son attestation (**à obtenir**), référencée sous 5.23.

| Mesure | Appl. | Justification | État | Preuve | Action prévue |
| --- | --- | --- | --- | --- | --- |
| 7.1 Périmètres de sécurité physique | Oui | Hérité de l'hébergeur (R-15) | Hérité | — | Attestation hébergeur |
| 7.2 Contrôles d'entrée physiques | Oui | Hérité de l'hébergeur (R-15) | Hérité | — | Attestation hébergeur |
| 7.3 Sécurisation des bureaux et installations | Oui | Hérité de l'hébergeur (R-15) ; bureaux | Hérité (centre de données) ; bureaux : absent | — | Attestation ; règle pour les bureaux |
| 7.4 Surveillance de la sécurité physique | Oui | Hérité de l'hébergeur (R-15) | Hérité | — | Attestation hébergeur |
| 7.5 Menaces physiques et environnementales | Oui | Hérité de l'hébergeur (R-15) | Hérité | — | Attestation hébergeur |
| 7.6 Travail dans les zones sécurisées | Oui | Hérité de l'hébergeur (R-15) | Hérité | — | Attestation hébergeur |
| 7.7 Bureau propre et écran verrouillé | Oui | R-17 | Absent | — | Règle des postes |
| 7.8 Emplacement et protection du matériel | Oui | Hérité de l'hébergeur (R-15) | Hérité | — | Attestation hébergeur |
| 7.9 Sécurité des actifs hors des locaux | Oui | R-17 | Absent | — | Chiffrement disque des portables (R-17) |
| 7.10 Supports de stockage | Oui | R-01, R-17 | Absent | — | Règle pour les vidages copiés en local et les supports amovibles |
| 7.11 Services supports | Oui | Hérité de l'hébergeur (R-15) | Hérité | — | Attestation hébergeur |
| 7.12 Sécurité du câblage | Oui | Hérité de l'hébergeur (R-15) | Hérité | — | Attestation hébergeur |
| 7.13 Maintenance du matériel | Oui | Hérité de l'hébergeur (R-15) | Hérité | — | Attestation hébergeur |
| 7.14 Mise au rebut ou réutilisation sécurisée | Oui | R-15, R-17 | Hérité (disques serveur) ; postes : absent | — | Attestation d'effacement ; règle des postes |

## 8. Mesures technologiques

| Mesure | Appl. | Justification | État | Preuve | Action prévue |
| --- | --- | --- | --- | --- | --- |
| 8.1 Terminaux des utilisateurs | Oui | R-17 | Absent | — | Règles des postes (R-17) |
| 8.2 Droits d'accès privilégiés | Oui | R-06 | Partiel | MFA `super_admin` (`infra/keycloak/realm-export.json`) | Fin du `root` direct, bastion (R-06) |
| 8.3 Restriction d'accès à l'information | Oui | Isolation entre clients | En place | `docs/adr/0086-isoler-les-clients-dans-la-base.md` | Phase 2 de la RLS |
| 8.4 Accès au code source | Oui | R-04 | Partiel | Branches, demandes de fusion, CI | Dépôt public : **à décider** (R-04) |
| 8.5 Authentification sécurisée | Oui | R-16 | En place | Keycloak OIDC, anti-force-brute, `StepUpGuard.java` | MFA pour tous (R-16) |
| 8.6 Dimensionnement | Oui | R-03 | Partiel | Tests k6 (`docs/adr/0040-perf-k6-slo-ci.md`) | Nœud dédié (R-03) |
| 8.7 Protection contre les logiciels malveillants | Oui | Fichiers déposés par les clients | Partiel | Images minimales ; WAF ModSecurity (règles CRS) à l'ingress (`infra/k8s/qualitos/values-preprod.yaml`, `modsecurity-snippet`) | Analyse des fichiers déposés dans la GED |
| 8.8 Gestion des vulnérabilités techniques | Oui | R-11, R-14 | Partiel | Trivy, OWASP DC, Semgrep, ZAP ; `.trivyignore` | Délais de correction, test d'intrusion (R-11, R-14) |
| 8.9 Gestion de configuration | Oui | R-03 ; reproductibilité | Partiel | Chart Helm et valeurs par environnement (`infra/k8s/qualitos/`) | Réglages Keycloak manuels à reverser au dépôt ; référentiel de durcissement |
| 8.10 Suppression de l'information | Oui | R-07 ; RGPD art. 28.3 g | Partiel | Export puis effacement certifié d'un client (`docs/adr/0163-fin-de-contrat-export-complet-puis-effacement-certifie.md`), non encore en production | Mise en production et recette (R-07) |
| 8.11 Masquage des données | Oui | RGPD art. 25 ; appels aux modèles d'IA | Partiel | Presidio avant appel à un modèle | Masquage des exports si besoin |
| 8.12 Prévention des fuites de données | Oui | R-18 ; appels aux modèles d'IA | Partiel | Échec fermé (`docs/adr/0102-routage-ia-par-tenant.md`), `apps/ai-service/infrastructure/providers/_allowlist.py`, gitleaks | Filtrage sortant (R-18) |
| 8.13 Sauvegarde de l'information | Oui | R-01, R-05 | Partiel | `infra/k8s/deps/60-backup.yaml`, `docs/runbooks/sauvegarde-et-restauration.md`, `docs/smsi/preuves/` | Copie hors serveur **à décider** (R-01), MinIO (R-05) |
| 8.14 Redondance | Oui | R-03 | Absent | — | Second nœud ou service managé (R-03) |
| 8.15 Journalisation | Oui | R-12 | Partiel | `docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md`, `apps/ai-service/infrastructure/persistence/json_prompt_audit_logger.py` | Centralisation, durées (R-12) |
| 8.16 Activités de surveillance | Oui | R-10 | Absent en préprod | `docs/runbooks/observability.md` (développement) | Activer `serviceMonitor`, alertes (R-10) |
| 8.17 Synchronisation des horloges | Oui | R-12 (horodatage) | Hérité | — | NTP du nœud à vérifier |
| 8.18 Utilitaires à privilèges | Oui | R-06 | Partiel | — | `kubectl`/`psql` nominatifs et tracés (R-06) |
| 8.19 Installation de logiciels en exploitation | Oui | R-13 | Partiel | Images `main-<sha>` passées par Trivy, `infra/k8s/auto-deploy.sh` | Vérification Cosign au tirage (R-13) |
| 8.20 Sécurité des réseaux | Oui | R-18 | Partiel | `infra/k8s/qualitos/templates/networkpolicy.yaml` (entrant) | Règles de sortie (R-18) |
| 8.21 Sécurité des services réseau | Oui | R-02 (transit) | Partiel | TLS ; CSP propre à QualitOS et WAF à l'ingress (`infra/k8s/qualitos/values-preprod.yaml`) | TLS 1.2 minimum, HSTS et en-têtes vérifiés le 2026-12-24 (`docs/smsi/preuves/2026-12-24-tls-et-en-tetes.md`) ; réglage de l'ingress à porter au dépôt |
| 8.22 Cloisonnement des réseaux | Oui | R-03 | Partiel | Espace de noms dédié + NetworkPolicies | Environnement dédié (R-03) |
| 8.23 Filtrage web | Oui (objet limité aux postes) | R-17 | Absent | — | Règle des postes ; à réévaluer |
| 8.24 Utilisation de la cryptographie | Oui | R-02 | Partiel | `AesGcmSecretCipher.java`, `docs/security/cbom.md`, `docs/adr/0169-cles-des-fournisseurs-d-ia-saisies-en-console.md`, `docs/adr/0170-la-cle-des-secrets-de-connecteurs-vient-d-un-secret-kubernetes.md` | Chiffrement au repos (R-02) |
| 8.25 Cycle de développement sécurisé | Oui | R-09 | En place | `CLAUDE.md` §18, `.github/workflows/ci.yml` | Revue par un pair (R-09) |
| 8.26 Exigences de sécurité des applications | Oui | RGPD art. 25 | En place | `docs/security/owasp-checklist-p3.md` à `p5` | — |
| 8.27 Architecture et ingénierie sécurisées | Oui | Isolation entre clients | En place | `CLAUDE.md` §18.3, ADR | — |
| 8.28 Codage sécurisé | Oui | R-14 | En place | Semgrep bloquant (`.github/workflows/ci.yml`) | — |
| 8.29 Tests de sécurité | Oui | R-14 | Partiel | `docs/adr/0039-dast-owasp-zap-ci.md`, `docs/adr/0042-chaos-engineering.md` | Test d'intrusion (R-14) |
| 8.30 Développement externalisé | Non | Aucun développement externalisé : tout le code livré est produit par l'équipe de l'éditeur | Sans objet | — | À réévaluer dès qu'un tiers produit du code livré |
| 8.31 Séparation des environnements | Oui | R-03 | Partiel | Développement local, préprod dans `qualitos-preprod` | Production séparée à son ouverture |
| 8.32 Gestion des changements | Oui | R-09 | Partiel | Demandes de fusion, CI unique, vidage avant mise à jour, `docs/runbooks/retour-arriere-production.md` | Approbation par un tiers (R-09) |
| 8.33 Informations de test | Oui | RGPD art. 25 | En place | Préproduction sans donnée réelle | Règle écrite avant le premier client |
| 8.34 Protection pendant les tests d'audit | Oui | R-14 | Absent | — | Règles pour les tests d'intrusion et audits |
