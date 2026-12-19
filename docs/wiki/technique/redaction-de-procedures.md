# Rédaction de procédures assistée par l'IA — carte technique

[← Retour à l'espace technique](README.md)

Décisions : [ADR 0166](../../adr/0166-redaction-de-procedures-assistee-par-l-ia.md)
(module, règles, droits, GED) et
[ADR 0167](../../adr/0167-recherche-web-a-sens-unique-pour-la-redaction-de-procedures.md)
(recherche web). Cette page dit où se trouve chaque morceau ; le code fait foi.

## Où vit le code

Module `com.openlab.qualitos.quality.procedure` de `apps/api-quality-engine` (§18.3) :

| Couche | Contenu |
|---|---|
| `domain/` | Agrégat `Procedure` (cycle de vie, versions, signatures, empreinte `ContentFingerprint`), listes fermées `ProcedureCatalog`, critères `ProcedureCriteria`, sections, port `ProcedureRepository`, exceptions |
| `application/` | `ProcedureService` (classe simple), invites `ProcedurePrompts`, mise en sections `ProcedureDraftMapper`, modèle local `LocalProcedureModel`, rendu `ProcedureRenderMapper`, ports (IA, GED, web, normes, annuaire, scellement, audit, client, acteur) |
| `infrastructure/` | `ProcedureJpaEntity` / `ProcedureJpaRepository` / `ProcedureMapper` / `ProcedureRepositoryAdapter`, `AiProcedureAdapter`, `GedPublicationAdapter`, `ProcedureContextAdapters`, `ProcedureBeanConfiguration` ; `render/` (PDF PDFBox, Word XWPF, diagrammes), `grounding/` (corpus RAG de la GED : interrogation `GedRagGroundingAdapter`, alimentation en arrière-plan `GedRagFeeder`), `websearch/` (appel ai-service) |
| `web/` | `ProcedureController` (`@Transactional` sauf autour des appels à l'IA, `@RequiresPermission`, second facteur), `ProcedureExceptionHandler`, `ProcedureWebDto` |

Côté `apps/ai-service` : routes `POST /v1/ai/websearch/procedure` (ADR 0167),
`POST /v1/ai/rag/retrieve` (passages du corpus sans réponse rédigée),
`POST /v1/ai/rag/ingest` (versement des versions GED publiées au corpus du client du
jeton ; réservé au client de service du moteur, 403 pour un jeton d'utilisateur, même
administrateur), `POST /v1/ai/rag/purge` (retrait des fragments des versions GED qu'une version
nouvellement versée remplace, dans la seule collection du client du jeton ;
réservée au client de service du moteur, 403 pour un jeton d'utilisateur) et
`POST /v1/ai/guard/screen` (filtre anti-injection appliqué à chaque source, sans appel
de modèle).

Rédiger, réécrire ou ajouter une section appellent l'IA hors transaction ; le service
ouvre une transaction courte pour enregistrer et journaliser (`ProcedureTransactions`).

## Contrat REST — `/api/v1/procedures`

| Méthode et chemin | Droit | Effet |
|---|---|---|
| `GET /options` | `document.acknowledge` | Listes fermées de la fenêtre |
| `GET /` | `document.acknowledge` | Résumés, plus récents d'abord |
| `GET /{id}` | `document.acknowledge` | Vue complète |
| `POST /generate` | `document.edit` | 201, brouillon 0.1 (mode `AI` ou `LOCAL`) |
| `PUT /{id}/content` | `document.edit` | En-tête et sections, avec le `lockVersion` lu (400 s'il manque, 409 si la procédure a changé) |
| `POST /{id}/sections/{sectionId}/ai-edit` | `document.edit` | Réécriture d'une section par l'IA |
| `POST /{id}/sections` | `document.edit` | Ajout d'une section avant l'historique |
| `POST /{id}/validate` | `document.edit` | Brouillon validé |
| `POST /{id}/modification-request` | `document.acknowledge` | Statut « modification demandée » |
| `PUT /{id}/signatories` | `document.edit` | Lignes de signataires (la première est le pilote) ; 409 une fois les signatures demandées ou la procédure approuvée |
| `POST /{id}/signature-requests` | `document.edit` | Signatures demandées |
| `POST /{id}/signatories/{signatoryId}/sign` | `document.acknowledge` + second facteur | Signature ; la dernière approuve, scelle (`procedure:{client}:{procédure}:{version}:{sha256}`, contexte `procedure`) et ancre |
| `GET /{id}/export?format=pdf\|docx` | `document.acknowledge` | Fichier en pièce jointe ; inscrit au journal d'audit, la procédure n'est pas modifiée |
| `POST /{id}/publish` | `document.publish` | Versement dans la GED sous `processId`, version approuvée et publiée par l'entrée d'approbation scellée de la GED (ADR 0168) ; sceau invérifiable : 409 `sealed-approval-refused`, rien n'est déposé |

Sans `document.edit`, la portée se réduit aux procédures créées par l'appelant ou dont il
est signataire ; au-delà, 404 (ADR 0081).

Refus : 400 `procedure-invalid`, 403 `procedure-signature-forbidden`, 404
`procedure-not-found`, 409 `procedure-invalid-state` (dont copie périmée) et
`procedure-stale-content` (empreinte lue différente), 502 `procedure-ai-output`, 503
`procedure-directory-unavailable` ; les refus de la passerelle IA et de la GED gardent
leurs statuts communs.

## Sortie de l'IA et modèle local

La génération appelle `AiGatewayClient.complete(…, ProcedureDraftSchema.DRAFT)` : le
schéma JSON de la procédure part dans `response_format` de `POST /v1/ai/complete`.
ai-service le transmet à Ollama en `format` (une grammaire contraint la sortie) ;
Mistral et Anthropic l'ignorent. `response_format` vaut `"json"` ou un schéma (objet,
4 000 caractères au plus, 422 au-delà) ; absent, rien ne change pour les autres
appelants. La réécriture et l'ajout d'une section n'envoient pas de schéma.

`AiProcedureAdapter` lit les clés sans espaces de bord, casse ni accents (`" références"`
vaut `references`), ignore les clés inconnues et refuse deux clés qui se confondent. Pour
une rédaction, il exige objet, domaine, au moins une étape, des lignes à la largeur de
leur tableau (2 colonnes pour définitions et responsabilités, 4 pour risques, indicateurs
et enregistrements), des notes de risque entières de 1 à 5, une activité nommée, une
nature d'étape `action` ou `decision` et un retour « non » entier de 0 au nombre
d'étapes. Tout écart : 502 `procedure-ai-output`. Une section réécrite ou ajoutée garde
la lecture de la maquette.

Fenêtre de contexte Ollama : `OLLAMA_NUM_CTX` (ai-service), 8 192 par défaut, `0` pour
laisser le défaut d'Ollama (4 096 en 0.32.3, qui coupe en silence une invite de génération
avec sources). Mesures et limites : ADR 0166, « Génération avec le modèle local ».

## Données

- `V194__procedures_redigees.sql` : table `procedures` (client, code unique par client,
  statut et mode contraints, contenu et listes en JSONB, empreinte, sceau, ancrage,
  document GED, `lock_version`). RLS posée par le socle sur `tenant_id`.
- `V195__procedure_rag_ingestion.sql` : versions de la GED déjà versées au corpus RAG.
- `V197__procedure_rag_ingestion_tentatives.sql` : statut (`INGESTED` / `FAILED`),
  nombre de tentatives et prochaine échéance d'une version en échec (15 min, doublé à
  chaque échec, abandon après 6).
- `V198__document_version_seals.sql` : preuve de l'approbation scellée sur la version de
  la GED (empreinte, contenu canonique, enveloppe de signature, ancrage, signataires).

## Versement dans la GED (ADR 0168)

`ProcedureService.publish` transmet la preuve (`GedPublicationPort.SealProof`) : version,
empreinte scellée, forme canonique du contenu (`ContentFingerprint.canonical`), sceau,
ancrage et signataires ayant signé. `GedPublicationAdapter` fait vérifier le sceau par
`SealedApprovalService.verify` AVANT de créer le document ou la version et de déposer le
PDF, puis `SealedApprovalService.accept` revérifie, conserve la preuve, approuve et publie
la version par la publication ordinaire de la GED. Module GED : `docs/sealed`
(`domain/SealedApproval`, `SealedGedVersion` ; `application/SealedApprovalService` ;
`infrastructure/` ; `web/SealedApprovalController`, lecture seule
`GET /api/v1/documents/{id}/sealed-approvals`). Journal :
`document.version.sealed_approval.accepted` (type `document`).

## Journal d'audit

Actions `procedure.generated` (avec le nombre de sources écartées au filtrage, s'il y en
a), `procedure.content.updated`, `procedure.section.ai-edited`, `procedure.section.added`,
`procedure.signatories.updated`, `procedure.validated`, `procedure.signatures.requested`,
`procedure.signed`, `procedure.approved`, `procedure.modification.requested`,
`procedure.exported`, `procedure.published` ; type de ressource `procedure`. Le résumé
porte le code et la version, jamais le contenu ni un nom.

## Tests

`ProcedureTest` (domaine), `ProcedureServiceTest` et `ProcedureApplicationHelpersTest`
(application), `ProcedureAdaptersTest`, `ProcedureRepositoryOnPostgresTest` et les bancs
`render/`, `grounding/`, `websearch/` (infrastructure), `ProcedureControllerTest` (web).
`ProcedureAdaptersTest` rejoue deux réponses réelles de Lucie-7B
(`src/test/resources/procedure/`, captées en préprod le 2026-12-19) : sans `format`,
refusée ; avec le schéma, lue jusqu'au brouillon de procédure.
