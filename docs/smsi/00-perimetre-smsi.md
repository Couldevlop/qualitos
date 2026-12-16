# Périmètre du SMSI (clauses 4.1 à 4.3)

| Version | Date | Propriétaire | Statut |
| --- | --- | --- | --- |
| 0.1 | 2026-12-11 | Direction, avec le RSSI (à désigner) | Projet — à valider par la direction |

## 1. Énoncé du périmètre

> Le SMSI couvre **la conception, le développement, l'intégration continue,
> le déploiement et l'exploitation du service SaaS QualitOS**, ainsi que le
> support aux clients de ce service, assurés par l'équipe de l'éditeur, sur
> l'infrastructure hébergée par **Hetzner, en Allemagne**.

## 2. Ce qui est dans le périmètre

| Élément | Description | Preuve |
| --- | --- | --- |
| Service SaaS QualitOS | Frontend Angular, API Spring (`api-core`, `api-quality-engine`), passerelle IA (`ai-service`), Keycloak, PostgreSQL, MinIO, Qdrant, Ollama | `infra/k8s/qualitos/`, `infra/k8s/deps/` |
| Environnement de préproduction | Seul environnement servi. Cluster k3s à **nœud unique**, espace de noms `qualitos-preprod` | `infra/k8s/qualitos/values-preprod.yaml`, `docs/runbooks/README.md` |
| Site de présentation, formulaires de contact et de devis, page d'administration du site, mesure d'audience (Umami) | Espace de noms `qualitos-site`, sur le même nœud, avec sa propre base PostgreSQL | `apps/site/`, `apps/site-contact/`, `infra/k8s/site/`, `docs/adr/0164-demande-de-devis-conservee-administration-du-site-et-mesure-d-audience.md` |
| Chaîne CI/CD | GitHub Actions (tests, SAST, SCA, scan d'image, DAST, secrets), registre `ghcr.io`, déploiement tiré par le cluster | `.github/workflows/`, `infra/k8s/auto-deploy.sh` |
| Code source | Dépôt GitHub du monorepo (public à ce jour) | — |
| Hébergement | Hetzner, Allemagne. **Question ouverte** : centre de données et région exacts | Déclaration de la direction |
| Équipe | Personnel de l'éditeur qui développe, déploie, administre et assure le support, et ses postes de travail | Déclaration de la direction |
| Données traitées | Données des clients (dossiers qualité, pièces jointes, comptes utilisateurs, journaux d'audit), données de l'éditeur (prospects via les formulaires de contact et de devis — les demandes de devis sont conservées, durée à fixer —, comptes d'administration, statistiques de visite du site sans cookie ni adresse IP conservée) | `docs/adr/0109-piste-d-audit-de-la-plateforme-et-ajout-seul-en-base.md` |

Aujourd'hui la préproduction ne contient que des jeux de recette, aucune donnée
réelle de client (voir `04-declaration-applicabilite.md`, mesure 8.33).

## 3. Exclusions et leur justification

| Exclusion | Justification |
| --- | --- |
| Édition on-premise installée chez un client | Le client l'exploite sur son infrastructure, sous sa propre responsabilité (`docs/adr/0082-une-edition-on-premise-et-une-licence-signee-hors-ligne.md`). Le **développement** de cette édition reste dans le périmètre, via la chaîne CI/CD. Le dossier de livraison est en cours de rédaction (docs/onprem/). |
| Autres projets de l'éditeur hébergés sur le même nœud | Hors de QualitOS. Leur cohabitation est traitée comme un **risque** (R-03 dans `03-registre-risques.md`), pas comme un actif du périmètre. |
| Sécurité physique des centres de données | Héritée de l'hébergeur. Elle reste dans la déclaration d'applicabilité au titre de la mesure 5.23 ; l'éditeur ne l'exclut pas, il la délègue, et doit en obtenir l'attestation (**à produire**). |
| Environnement de production | N'existe pas. Le périmètre sera révisé à son ouverture. |
| Modules de conformité offerts aux clients (RGPD, NIS2, Standards Hub) | Ce sont des fonctions du produit ; leur sécurité est couverte comme le reste du service, mais leur contenu ne vaut pas preuve pour l'éditeur. |

## 4. Contexte (clause 4.1)

Enjeux internes :

- équipe réduite : une seule personne développe, fusionne et déploie
  (voir mesure 5.3) ;
- infrastructure à nœud unique, partagée avec d'autres projets, disque occupé à
  80 % et OOM constatés (`docs/adr/0058-exploitation-de-la-production.md`) ;
- sécurité applicative avancée (isolation par RLS, piste d'audit en ajout seul,
  CI bloquante) mais système de management à construire.

Enjeux externes :

- attentes des DSI et RSSI clients : questionnaires sécurité, DPA, localisation
  des données (voir `07-faq-questionnaires-dsi.md`) ;
- RGPD : rôle de sous-traitant pour les données des clients, de responsable de
  traitement pour les comptes et prospects ;
- cibles sectorielles régulées (santé, secteur public) : HDS ou SecNumCloud
  possibles selon les clients visés (**à décider** : cibles commerciales).

## 5. Parties intéressées (clause 4.2)

| Partie intéressée | Attentes en sécurité | Traitement dans le SMSI |
| --- | --- | --- |
| Clients (organisations) | Isolation, confidentialité, disponibilité, réversibilité, notification des violations, liste des sous-traitants | DPA en cours de rédaction (docs/contrats/), `05-sous-traitants.md`, `06-plan-reponse-incidents.md` |
| Utilisateurs des clients | Protection de leurs données personnelles, MFA | `01-politique-securite.md` §2 |
| Cabinets partenaires | Accès borné et accordé par le client | `docs/adr/0106-cabinets-partenaires.md` ; clause contrat partenaire en cours de rédaction (docs/contrats/) |
| Prospects (formulaire du site) | Confidentialité de leurs coordonnées | `05-sous-traitants.md` (OVH) |
| Direction de l'éditeur | Maîtrise des risques, crédibilité commerciale, certification | Ce dossier |
| Personnel de l'éditeur | Règles claires, outils sûrs | `01-politique-securite.md` |
| Hébergeur et fournisseurs | Respect de leurs conditions | `05-sous-traitants.md` |
| Autorités (CNIL, ANSSI/CERT-FR) | Notification des violations, coopération | `06-plan-reponse-incidents.md` |

## 6. Interfaces et dépendances

- Hetzner : infrastructure physique et réseau du nœud.
- GitHub : hébergement du code, CI, registre d'images.
- OVH : DNS du domaine `qualitos.fr` et boîte de courriel `contact@`.
- Fournisseurs d'IA : Ollama local par défaut ; Mistral et Anthropic seulement
  si un client les épingle (`docs/adr/0102-routage-ia-par-tenant.md`).

Le détail est dans `05-sous-traitants.md`.
