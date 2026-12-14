# Réponses aux questionnaires sécurité des DSI et RSSI

| Version | Date | Propriétaire | Statut |
| --- | --- | --- | --- |
| 0.1 | 2026-12-11 | RSSI (à désigner) | Projet — à valider par la direction |

Règle : répondre **l'état réel**, avec sa preuve, et le plan quand il manque
quelque chose. Ne jamais citer les cibles de la spécification (99,95 %,
RTO < 1 h, RPO < 5 min) comme des engagements : elles ne sont pas tenues
aujourd'hui. Ne jamais affirmer une certification.

Contexte à rappeler d'abord : **QualitOS ne fonctionne aujourd'hui qu'en
préproduction**, sans donnée réelle de client.

| Question | Réponse actuelle | Preuve | Ce qui manque |
| --- | --- | --- | --- |
| Où sont hébergées nos données ? Hébergeur certifié ? | Chez **Hetzner, en Allemagne** (UE). | Déclaration de la direction ; `docs/smsi/05-sous-traitants.md` | Centre de données exact (question ouverte) ; attestation de sécurité de l'hébergeur à obtenir. Pas d'hébergement HDS ni SecNumCloud aujourd'hui. |
| Comment nos données sont-elles isolées de celles des autres clients ? | Identifiant client lu du jeton, jamais de la requête ; Row-Level Security PostgreSQL sur toute table client ; rôle applicatif non superutilisateur. Base dédiée ou édition on-premise possibles. | `docs/adr/0001-multi-tenant-via-jwt-claim.md`, `docs/adr/0086-isoler-les-clients-dans-la-base.md`, `docs/adr/0082-une-edition-on-premise-et-une-licence-signee-hors-ligne.md` | Test d'intrusion externe de l'isolation. |
| Chiffrement en transit ? | TLS avec certificats Let's Encrypt sur toutes les URL publiques. | `infra/k8s/qualitos/values-preprod.yaml` | Versions TLS de l'ingress à vérifier ; pas de chiffrement entre services internes. TLS hybride post-quantique disponible mais inactif (`docs/adr/0015-hybrid-pq-tls.md`). |
| Chiffrement au repos ? Qui détient les clés ? | Seuls les secrets relisibles (mots de passe SMTP des clients) sont chiffrés (AES-256-GCM). | `apps/api-core/src/main/java/com/openlab/qualitos/core/secret/AesGcmSecretCipher.java` | Volumes, pièces jointes et sauvegardes **non chiffrés** ; pas de KMS (R-02). |
| Sauvegardes : fréquence, rétention, hors site, tests ? | Quotidienne à 02h00 UTC, 14 jours, plus un vidage avant chaque mise à jour. Restauration éprouvée le 2026-08-15 (`docs/adr/0058-exploitation-de-la-production.md`) ; règle adoptée : un test par trimestre, compte rendu dans `docs/smsi/preuves/`. | `infra/k8s/deps/60-backup.yaml`, `docs/runbooks/sauvegarde-et-restauration.md` | **Pas de copie hors serveur** (décision reportée, risque accepté temporairement : R-01) ; pièces jointes non sauvegardées (R-05) ; RPO réel d'environ 24 h. |
| PCA / PRA, RTO / RPO ? | Pas de PCA ni de PRA écrit. Nœud unique. | `docs/adr/0058-exploitation-de-la-production.md` (« Limites reconnues ») | Environnement redondant, PRA testé ; annoncer des valeurs réalistes. |
| Réversibilité, export en fin de contrat ? | Exports par module (tableurs, PDF, journal d'audit scellé). | `docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md` | Export complet d'un client dans un format ouvert ; procédure contractuelle (docs/contrats/, en cours de rédaction). |
| Suppression des données en fin de contrat ? | Le compte client est désactivé, pas effacé. | `apps/api-core/src/main/java/com/openlab/qualitos/core/tenant/TenantService.java` | Purge et certificat d'effacement (R-07) ; les sauvegardes conservent 14 jours glissants. |
| Durée de conservation des journaux et de la piste d'audit ? | Piste d'audit métier et éditeur en ajout seul, chaînée, exportable et scellée. | `docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md` | Durées non définies ; journaux techniques non centralisés (R-12). |
| Accès du personnel de l'éditeur à nos données ? | Les actes de l'éditeur via la console sont tracés ; un cabinet tiers n'accède qu'avec votre accord, pour une durée bornée. | `docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md`, `docs/adr/0106-cabinets-partenaires.md` | Les accès d'administration à l'infrastructure ne sont pas nominatifs ni tracés (R-06) ; procédure d'accès support avec votre accord à produire. |
| Liste des sous-traitants ultérieurs ? | Hetzner (hébergement, Allemagne) ; Mistral et Anthropic seulement si vous choisissez ces fournisseurs d'IA ; fournisseurs de l'éditeur sans vos données : GitHub, OVH. | `docs/smsi/05-sous-traitants.md` | DPA signés avec chacun ; encadrement des transferts hors UE (R-08). |
| L'IA utilise-t-elle nos données ? Pour entraîner des modèles ? | Fournisseur choisi par client, sans repli silencieux ; défaut : modèle local, rien ne sort ; données personnelles masquées avant tout appel ; débit et quota bornés. | `docs/adr/0102-routage-ia-par-tenant.md`, `apps/ai-service/infrastructure/guardrails/presidio_pii_filter.py`, `docs/adr/0017-ai-guardrails-llm-dos.md` | Engagement contractuel de non-entraînement ; durée de conservation des journaux de requêtes ; vérification des conditions de chaque fournisseur. |
| MFA, SSO, LDAP ? | Second facteur obligatoire pour les administrateurs ; ré-authentification renforcée sur les actes sensibles ; OIDC ; connecteur LDAP. | `infra/keycloak/realm-export.json`, `docs/runbooks/keycloak-spi-ldap.md` | Second facteur imposable à tous les utilisateurs : à décider et documenter. |
| Délai de notification d'une violation ? | Engagement proposé : notification au client sous 24 h après prise de connaissance (**à valider**). | `docs/smsi/06-plan-reponse-incidents.md` | Validation par la direction ; clause du DPA. |
| Gestion des vulnérabilités, test d'intrusion ? | Analyse statique, dépendances, images, test dynamique et secrets en CI, bloquants sur Critique et Haute. Contact sécurité : `contact@qualitos.fr`, dans un `security.txt` versionné (en ligne après fusion et déploiement du site). | `.github/workflows/ci.yml`, `docs/adr/0039-dast-owasp-zap-ci.md`, `apps/site/.well-known/security.txt` | Pas de test d'intrusion externe (R-14) ; délais de correction à décider. |
| Classification des données ? | Pas de schéma de classification. | — | À produire (mesure 5.12). |
| Certifications (ISO 27001, HDS, SOC 2, SecNumCloud) ? | Aucune. Ce dossier pose le socle du SMSI en vue d'ISO 27001. | `docs/smsi/README.md`, `docs/spec/roadmap.md` | Audit interne, revue de direction, certification. |
| Sécurité du code et de la chaîne d'approvisionnement ? | SBOM et signature Cosign des versions publiées ; images de base minimales épinglées ; Trivy bloquant avant déploiement. | `.github/workflows/release.yml`, `.github/workflows/cd-preprod.yml`, `docs/adr/0047-base-python-chainguard.md` | Images de préproduction non signées (R-13) ; le dépôt est public (R-04). |
| Avez-vous une politique de sécurité ? | Oui, en projet, à valider par la direction. | `docs/smsi/01-politique-securite.md` | Approbation. |
