# Fournisseurs et sous-traitants ultérieurs (mesures 5.19 à 5.23, RGPD art. 28)

| Version | Date | Propriétaire | Statut |
| --- | --- | --- | --- |
| 0.1 | 2026-12-11 | Référent protection des données (à désigner) | Projet — à valider par la direction |

Liste établie à partir du dépôt et des déclarations de la direction. Pour
chaque fournisseur, la **base juridique et le mécanisme de transfert sont à
confirmer** à la lecture de ses conditions et de son accord de traitement
(DPA) ; aucun accord signé n'est constaté à ce jour (R-08). Le DPA proposé aux
clients est en cours de rédaction (docs/contrats/).

## 1. Sous-traitants ultérieurs (traitent des données des clients)

| Fournisseur | Service | Données traitées | Localisation | Base / transfert (à confirmer) | Preuve dans le dépôt | Actions |
| --- | --- | --- | --- | --- | --- | --- |
| **Hetzner** | Hébergement du nœud k3s : préproduction, site, toutes les données au repos et les sauvegardes | Toutes les données du service : bases, pièces jointes, sauvegardes, journaux | Allemagne (déclaration de la direction). **Question ouverte** : centre de données exact | UE, pas de transfert ; DPA Hetzner **à signer et archiver** | Aucune (l'hébergeur n'est pas nommé dans le dépôt) | Nommer le centre de données ; obtenir l'attestation de sécurité (ISO 27001 ou équivalent) ; consigner dans `preuves/` |
| **Mistral AI** | Modèle de langage, **seulement pour un client qui l'épingle** | Requêtes redactées (données personnelles masquées par Presidio) | **À confirmer** (UE annoncée par le fournisseur, à vérifier) | DPA à signer ; non-entraînement à vérifier | `apps/ai-service/infrastructure/providers/_allowlist.py`, `docs/adr/0102-routage-ia-par-tenant.md` | Pas le défaut en préproduction (`AI_DEFAULT_PROVIDER: ollama`) ; confirmer si une clé est provisionnée en préproduction |
| **Anthropic** | Modèle de langage, **seulement pour un client qui l'épingle** | Requêtes redactées | États-Unis (**à confirmer**) | Transfert hors UE : CCT ou cadre UE-États-Unis **à confirmer** ; DPA et non-entraînement à vérifier | `apps/ai-service/infrastructure/providers/_allowlist.py`, `docs/adr/0102-routage-ia-par-tenant.md` | Idem ; informer le client du transfert avant qu'il épingle ce fournisseur |

## 2. Fournisseurs de l'éditeur (pas de données des clients en exploitation)

| Fournisseur | Service | Données traitées | Localisation | Base / transfert (à confirmer) | Preuve dans le dépôt | Actions |
| --- | --- | --- | --- | --- | --- | --- |
| **GitHub** (Microsoft) | Code source, CI (GitHub Actions), registre d'images `ghcr.io` | Code, images, journaux de CI ; aucune donnée de client (jeux de recette seulement) | États-Unis (**à confirmer**) | Transfert hors UE à encadrer (CCT / cadre UE-États-Unis) | `.github/workflows/cd-preprod.yml`, `infra/k8s/qualitos/values.yaml` | MFA de tous les comptes ; décision sur le dépôt public (R-04) |
| **OVH** | DNS du domaine `qualitos.fr` ; boîte `contact@qualitos.fr` ; relais SMTP du formulaire de contact du site | Messages des prospects et des correspondants (nom, adresse, contenu) | France (**à confirmer** pour l'offre courriel) | UE ; DPA OVH à archiver | `docs/runbooks/site-qualitos-fr.md`, `infra/k8s/site/deploy.sh` | Également canal de signalement de sécurité (`contact@qualitos.fr`) |
| **Let's Encrypt** (ISRG) | Certificats TLS | Noms de domaine | États-Unis (**à confirmer**) | Aucune donnée personnelle |
| **Google Fonts** | Polices du site de présentation, chargées par le navigateur du visiteur | Adresse IP et en-têtes du navigateur des visiteurs du site | **À confirmer** (transfert hors UE possible) | Base juridique à confirmer ; alternative : héberger les polices sur le site | `apps/site/nginx.conf` (CSP : `fonts.googleapis.com`, `fonts.gstatic.com`) | **À décider** | `infra/k8s/qualitos/values-preprod.yaml` (`letsencrypt-prod`) | — |
| **Chainguard**, registres d'images publics | Images de base | Aucune | — | Aucune donnée | Dockerfiles, `docs/adr/0047-base-python-chainguard.md` | Suivi chaîne d'approvisionnement (5.21) |

## 3. Composants sans sous-traitant

| Composant | Pourquoi ce n'est pas un sous-traitant | Preuve |
| --- | --- | --- |
| Ollama (modèle local, défaut de la préproduction) | Tourne sur l'infrastructure de l'éditeur : aucune donnée ne sort | `infra/k8s/qualitos/values-preprod.yaml` (`AI_DEFAULT_PROVIDER: ollama`), `infra/k8s/deps/40-ollama-external.yaml` |
| Messagerie de la plateforme | Chaque client règle son propre serveur SMTP ; il en est le fournisseur, pas l'éditeur | `docs/adr/0127-chaque-organisation-parametre-sa-messagerie.md` |
| Receptacle de courriel de la préproduction | Retient les messages dans le cluster, ne remet rien | `infra/k8s/qualitos/values-preprod.yaml` (`mailcatcher`) |

## 4. Tenue de la liste

- Revue : à chaque ajout ou retrait, et au moins une fois par an.
- Information des clients avant tout nouveau sous-traitant ultérieur (clause
  du DPA, docs/contrats/).
- Attestations et DPA archivés dans `preuves/` (**à produire**).
