# ADR 0168 — La GED accepte une approbation scellée et ancrée hors d'elle

- **Statut** : Proposé
- **Date** : 2026-12-18
- **Portée** : `apps/api-quality-engine` — module `docs/sealed` (`domain/`,
  `application/`, `infrastructure/`, `web/`), migration
  `V196__document_version_seals.sql`, versement du module `procedure`
  (`GedPublicationPort`, `GedPublicationAdapter`, `ProcedureService.publish`,
  `ContentFingerprint.canonical`) ; `apps/web` — fiche document de la GED
- **S'appuie sur** : ADR 0166 (rédaction de procédures, « limite à arbitrer »),
  ADR 0099 (circuit de signature de la GED), ADR 0081 (hors de portée = 404),
  ADR 0011 (enveloppe de signature hybride), ADR 0086 (RLS)

## Contexte

L'ADR 0166 laissait un point ouvert : la procédure approuvée dans « Nouveau processus »
entrait dans la GED en brouillon, la GED n'admettant une version approuvée qu'au terme de
son propre circuit (un à trois signataires distincts de l'auteur). Deux voies étaient
proposées : refaire signer la version dans la GED, ou ouvrir dans la GED une entrée qui
reconnaisse une approbation scellée et ancrée hors d'elle.

Décision des fondateurs (option 2) : la GED accepte directement l'approbation déjà
scellée et ancrée dans « Nouveau processus ». Le document arrive approuvé et publié, avec
sa preuve : signataires et dates de signature, empreinte SHA-256, signature hybride,
référence d'ancrage. Le rédacteur peut avoir signé seul : la règle « l'auteur ne signe
pas » de la GED ne s'applique pas sur ce chemin. Le circuit ordinaire de la GED reste
inchangé pour tout le reste.

## Décision

1. **Une entrée en processus, jamais en HTTP.** `SealedApprovalService` (couche
   application, classe simple) offre `verify` et `accept`. Aucun contrôleur n'expose
   l'écriture : seul le module qui a scellé l'approbation l'appelle. Le contrôleur du
   module ne sert que la lecture des preuves
   (`GET /api/v1/documents/{id}/sealed-approvals`, droit de lecture du document, 404
   hors du client).
2. **Rien n'est cru sur parole.** La GED vérifie l'approbation (`SealedApproval.verify`,
   domaine) avant toute écriture :
   - l'empreinte est une SHA-256 hexadécimale, et la GED la **recalcule elle-même** sur le
     contenu approuvé reçu sous sa forme canonique ;
   - la signature hybride se vérifie (`HybridSignatureService.verify`, clés de confiance
     de la plateforme) sur un message que la GED **reconstruit** :
     `procedure:{client du jeton}:{procédure}:{version}:{empreinte}`. Une signature posée
     pour un autre usage, un autre client ou une autre version ne passe pas ; une
     enveloppe illisible vaut une signature invalide ;
   - une référence d'ancrage est présente ;
   - au moins un signataire, et chaque signature porte sur l'empreinte scellée.
   Le premier point invérifiable lève `SealedApprovalRefusedException` (409
   `sealed-approval-refused`) ; rien n'est approuvé ni publié.
3. **Les règles de la version sont sur l'agrégat** (`SealedGedVersion`) : seul un
   document de type PROCÉDURE, non archivé, reçoit le sceau ; la version est un
   brouillon qui porte son fichier (on approuve sur pièce, comme dans le circuit
   ordinaire) et n'a jamais reçu de sceau.
4. **Ordre du versement** (`GedPublicationAdapter`) : vérification du sceau, PUIS création
   du document ou de la version et dépôt du PDF, PUIS acceptation (qui revérifie tout).
   Un sceau invérifiable ne laisse ni document ni fichier dans le stockage objet.
5. **Approbation puis publication ordinaire.** La version passe APPROUVÉE — approbateur :
   le dernier signataire, à la date de sa signature — puis est publiée par
   `DocumentService.publishVersion` : version précédente obsolète, version courante,
   document en vigueur, prochaine revue. Aucun de ces effets n'est recopié.
6. **La preuve est conservée** dans `document_version_seals` (V196) : client, document,
   version (unique), source, procédure et version source, empreinte, contenu canonique,
   enveloppe de signature (TEXT), référence d'ancrage, signataires figés (JSONB), qui a
   versé et quand. Isolement par `tenant_id` (RLS posée par le socle).
7. **Journal d'audit** : `document.version.sealed_approval.accepted`, type de ressource
   `document`, dans le journal chaîné du client.
8. **Affichage** : la fiche document montre, pour chaque version concernée, « Approuvée et
   scellée dans Nouveau processus », les signataires et leurs dates, l'empreinte et la
   référence d'ancrage. Ni le contenu canonique ni l'enveloppe ne sortent de la base.

## Ce que l'empreinte lie, et ce qu'elle ne lie pas

L'empreinte scellée par « Nouveau processus » est celle du contenu approuvé sous sa forme
canonique (titre et sections, `ContentFingerprint`). Ce n'est pas l'empreinte du texte ni
du PDF de la version GED, qui sont des rendus de ce contenu : la GED ne peut pas les
recalculer. La GED vérifie donc l'empreinte sur la forme canonique qu'elle reçoit et
qu'elle conserve dans la preuve ; le texte et le PDF de la version sont produits par le
module à partir de la même procédure, dans la même transaction.

## Alternatives écartées

- **Faire passer la version par le circuit de la GED** (option 1) : écartée par les
  fondateurs ; elle redemandait des signatures déjà données et interdisait au rédacteur
  de signer seul.
- **Écrire le statut dans les tables de la GED** : aucune vérification, n'importe quel
  appelant pouvait publier un document non approuvé.
- **Vérifier la signature sur le message fourni par l'appelant** : la GED aurait accepté
  toute signature de la plateforme, quel qu'en soit l'usage.
- **Colonnes sur `document_versions`** : la RLS du socle porte sur `tenant_id`, que cette
  table n'a pas ; une table de preuve dédiée porte le client.

## Conséquences

- « Valider et créer le processus » rend un document de la GED approuvé et publié.
- Le paquet `docs` reste plat (dette décidée) ; l'entrée nouvelle est en quatre couches
  dans `docs/sealed` et ne s'appuie sur les classes plates qu'en infrastructure.
- Un refus du sceau pendant le versement répond 409 ; la procédure reste approuvée et non
  versée.

## Tests d'invariant

- Domaine (JUnit nu) : `SealedGedVersionTest` (sceau accepté, auteur seul signataire,
  signature fausse, absente ou d'un autre client, empreinte qui ne correspond pas,
  empreinte mal formée, ancrage absent, signatures sur une autre empreinte, document non
  procédure, archivé, version non brouillon, sans fichier, déjà scellée).
- Application (ports simulés) : `SealedApprovalServiceTest` (rien n'est écrit sur un
  refus).
- Infrastructure : `SealedApprovalAdaptersTest` ; `SealedApprovalOnPostgresTest`
  (PostgreSQL réel, vraie signature hybride : publication, preuve, journal, unicité,
  refus sans trace, isolement par client).
- Web : `SealedApprovalControllerTest` (forme, 404, 409, aucune écriture HTTP).
- Versement : `ProcedureAdaptersTest` (vérification avant tout dépôt),
  `ProcedureServiceTest` (preuve transmise).
- Écran : `documents-detail.component.spec.ts`, `documents.service.spec.ts`.

## Références

CLAUDE.md §11, §18.2 #2, #5, §18.3 ; ADR 0011, 0081, 0086, 0099, 0166.
