# ADR 0171 — Preuves déposées et analysées depuis l'espace d'une norme

- **Statut** : Proposé
- **Date** : 2026-12-20
- **Portée** : `api-quality-engine` : sous-module `standards.evidenceupload` (domaine,
  application, infrastructure, web) ; module `standards.suggestion` (analyse en
  arrière-plan, migration V202, table `standard_evidence_analyses`, lectures par norme
  adoptée) ; `auditlog` (exclusion de types de ressource). `apps/web` : onglet *Mes
  preuves* de la fiche d'adoption, carte de suggestion partagée, indicateurs de la norme,
  en-têtes de la matrice des exigences du SMI, panneau « Journal d'audit ancré » du hub
  IMS.
- **S'appuie sur** : ADR 0094 (GED : contrôle du type, signature binaire, déduplication
  SHA-256), ADR 0165 (suggestions de rattachement de preuves), ADR 0017 (garde-fous IA)

## Contexte

Décisions des fondateurs :

1. Dans *Mes preuves*, on téléverse directement un fichier ou une image. Il entre dans la
   GED existante, sans second stockage, puis il est lié comme preuve DOCUMENT à
   l'exigence (tout type de preuve depuis l'ADR 0175). Les contrôles existants s'appliquent : droits, client tiré du jeton.
2. L'analyse IA est proposée au moment de lier. Les suggestions s'affichent dans l'espace
   de la norme, avec le même contenu que `/standards-suggestions`, et se décident sur
   place. Un badge durable remplace le message de 8 secondes. `/standards-suggestions`
   reste.
3. Les indicateurs de la norme et la matrice du SMI montrent « prouvé » et « suggéré en
   attente » ; une suggestion en attente ne compte jamais dans le taux prouvé.
4. Le panneau du journal d'audit du hub IMS exclut les événements CAPA et DMAIC, par un
   paramètre d'exclusion au serveur, et s'appelle « Journal d'audit ancré ».

Mesures en préproduction (image `main-c6932a92b986`, modèle local sur processeur) :

| Document analysé | Réponse HTTP | Durée de l'appel au modèle |
| --- | --- | --- |
| Politique de quelques lignes (≈ 450 caractères), un candidat | 200 en 51,8 s | 51,1 s |
| Texte de 20 048 caractères | 504 à 60,3 s (ingress) | 181,6 s, terminés dans le vide |
| Image PNG liée comme preuve | 200 en 0,4 s, `DOCUMENT_UNREADABLE` | aucun appel |

Une analyse dépasse donc la limite de 60 s de l'ingress dès que le document est long.

## Décision

**Analyse en arrière-plan.** `POST /api/v1/standards/evidence-suggestions/analyze` rend
`202` et l'état de l'analyse (`AnalysisView` : `RUNNING`, puis `DONE` avec le résultat, ou
`FAILED` avec sa raison). Le travail tourne dans un pool borné du moteur (2 fils, file de
8, 2 places par client en cours et en file), qui pose le client et le contexte de sécurité
de la demande pour la durée du travail. L'écran relit l'analyse toutes les 5 secondes
(`GET /analyses/{id}`) et retrouve, après un rechargement, celles encore en cours de la
norme (`GET /analyses?adoptionId=`). L'état est persisté (V202) : une seule analyse en
cours par preuve (index unique partiel) ; une analyse encore en cours quinze minutes après
son début est une orpheline (moteur redémarré) et passe en échec `EXPIRED` à la lecture ;
une analyse relue avant d'être close n'est pas écrasée par un résultat tardif. File
pleine ou places du client prises : l'analyse est rendue en échec (`SATURATED`,
`TENANT_BUSY`), rien n'est lancé.

**Dépôt d'un fichier.** `POST /api/v1/document-files/standards-evidence/{adoptionId}`
(multipart : `file`, `requirementId`, `note`). La route vit sous `/api/v1/document-files`
parce que c'est le seul préfixe auquel l'ingress accorde 52 Mo de corps et sur lequel le
pare-feu ne lit pas le corps binaire ; ailleurs la limite est de 12 Mo. Le fichier devient
un document de la GED par ses services (`DocumentService.createDocument`, puis
`DocumentFileService.upload` sur la version créée) : code unique, contrôle du type et de la
signature binaire, taille, quota, déduplication s'appliquent comme à tout dépôt. Puis la
preuve est posée par `StandardsService.linkEvidence`. Les deux écritures sont dans une
transaction posée au contrôleur. Le dépôt exige `DOCUMENT_EDIT`, le droit d'écrire dans
la GED ; l'acteur et le client viennent du jeton.

Le document créé est un **enregistrement** (`RECORD`) : une preuve est de l'information
documentée conservée. Son code est `PRV-aaaammjj-hhmmss-XXXXXX` (horodatage UTC et six
caractères tirés au hasard), son titre le nom du fichier sans extension (255 caractères au
plus), son propriétaire la personne qui dépose, sa description « Preuve déposée depuis le
Standards Hub. ».

**Images.** Aucun modèle de vision n'est ajouté. Le formulaire prévient qu'une image ne
produit aucune suggestion ; si l'analyse est lancée quand même, elle se clôt en
`DOCUMENT_UNREADABLE` sans appel au modèle, et l'écran le dit.

**Suggestions dans l'espace de la norme.** `GET /adoptions/{adoptionId}` rend les
suggestions en attente nées des preuves de **cette** norme (portée d'origine : liste et
badge de l'onglet), et la conformité de cette norme comme **cible** : le prouvé, et à part
les points et le nombre des suggestions en attente qui la visent. La carte de détail est
celle de `/standards-suggestions`, extraite dans un module partagé ; les gestes et les
rôles ne changent pas. `GET /compliance` rend la même conformité norme par norme, pour les
en-têtes de la matrice du SMI. Les cases de la matrice ne changent pas : elles ne comptent
que le prouvé.

**Journal d'audit ancré.** `GET /api/v1/audit/events` accepte `excludeResourceType`
(répétable). Les exclusions se font en base, avant la pagination ; une liste vide vaut
« sans filtre ». Elles ne se combinent pas avec les autres filtres (action, ressource,
acteur, période) : la demande est refusée en 400 plutôt que de rendre une liste qui ne dit
pas ce qu'elle a écarté. Le hub IMS exclut `capa_case`, `capa_evidence` et
`dmaic-resolution`.

## Conséquences

- La réponse de `POST /analyze` change de forme (`AnalysisView` en 202 au lieu du résultat
  en 200). Le seul appelant est l'écran de la fiche d'adoption, livré avec.
- Le stockage objet n'entre pas dans la transaction : si la preuve est refusée après le
  versement du fichier, l'objet reste sans document ; le balayage des objets orphelins de
  la GED le reprend.
- Le dépôt demande le droit d'écrire dans la GED : un simple utilisateur lie une preuve
  existante, mais ne dépose pas de fichier (403, message à l'écran).
- Une analyse en échec ne se relance pas depuis l'écran.
- Les rapports 8D (`eightd_report`) restent dans le journal ancré : ils ne sont ni CAPA ni
  DMAIC.

## Vérification

- Domaine en JUnit nu (`EvidenceAnalysis`, `EvidenceDeposit`), applications sur ports
  simulés, pool de fond en test unitaire, adaptateurs GED et Standards Hub en Mockito,
  persistance de V202 et requête d'exclusion du journal sur PostgreSQL réel
  (Testcontainers), contrôleurs en `@WebMvcTest`.
- `HexagonalArchitectureTest` garde les dépendances des deux modules.
- Écrans en Karma : relecture de l'analyse, badge, décision sur place, avertissement image,
  « prouvé » et « suggéré en attente », cases de la matrice inchangées, exclusion
  demandée par le hub.
