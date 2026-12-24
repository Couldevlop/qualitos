# Rédaction de procédures assistée par l'IA — carte technique

[← Retour à l'espace technique](README.md)

Décisions : [ADR 0166](../../adr/0166-redaction-de-procedures-assistee-par-l-ia.md)
(module, règles, droits, GED) et
[ADR 0167](../../adr/0167-recherche-web-a-sens-unique-pour-la-redaction-de-procedures.md)
(recherche web), [ADR 0173](../../adr/0173-controles-du-brouillon-de-procedure-redige-par-l-ia.md)
(contrôles du brouillon rédigé par l'IA). Cette page dit où se trouve chaque morceau ; le code fait foi.

## Où vit le code

Module `com.openlab.qualitos.quality.procedure` de `apps/api-quality-engine` (§18.3) :

| Couche | Contenu |
|---|---|
| `domain/` | Agrégat `Procedure` (cycle de vie, versions, signatures, empreinte `ContentFingerprint`), listes fermées `ProcedureCatalog`, critères `ProcedureCriteria` (dont les références admises `allowedReferences`), contrôles du brouillon de l'IA `AiDraftReview`, sections, port `ProcedureRepository` ; tâche de génération `GenerationJob` (états `GenerationStatus`, refus `GenerationFailure`, échéance) et son port `GenerationJobRepository` ; exceptions |
| `application/` | `ProcedureService` (classe simple), invites `ProcedurePrompts`, mise en sections `ProcedureDraftMapper`, modèle local `LocalProcedureModel`, rendu `ProcedureRenderMapper`, ports (IA, GED, web, normes, annuaire, scellement, audit, client, acteur, fil de fond `GenerationExecutor`, traduction des échecs `GenerationFailures`), issue d'une demande `GenerationOutcome` |
| `infrastructure/` | `ProcedureJpaEntity` / `ProcedureJpaRepository` / `ProcedureMapper` / `ProcedureRepositoryAdapter`, `AiProcedureAdapter`, `GedPublicationAdapter`, `ProcedureContextAdapters`, `ProcedureBeanConfiguration` ; `render/` (PDF PDFBox, Word XWPF, diagrammes), `grounding/` (corpus RAG de la GED : interrogation `GedRagGroundingAdapter`, alimentation en arrière-plan `GedRagFeeder`), `websearch/` (appel ai-service), `generation/` (table des tâches `ProcedureGenerationJobJpaEntity` / `GenerationJobRepositoryAdapter`, fil de fond `BackgroundGenerationExecutor`, `GenerationFailureAdapter`, balayage `ProcedureGenerationSweeper`, arrêt `ProcedureGenerationShutdown`) |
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

## Rédaction par l'IA en arrière-plan

La réponse d'un modèle local sur CPU dépasse le délai de l'ingress (60 s) : la rédaction
par l'IA est une tâche de fond (table `procedure_generation_jobs`, V200).

1. `POST /generate` en mode `AI` valide les critères et le rédacteur dans la demande,
   inscrit la tâche `EN_COURS` (transaction courte, validée avant que le fil ne la lise)
   et répond 202 avec la tâche et l'en-tête `Location`.
2. Avant l'inscription, `AiGuardGenerationAdmission` passe les garde-fous IA du client
   (débit, quota, disjoncteur) : un refus ne prend aucune place.
3. `BackgroundGenerationExecutor` (4 fils, file de 16, 2 places par client en cours et en
   file) pose `TenantContext` et le `SecurityContext` de la demande, exécute
   `ProcedureService.runAi`, puis les retire. Places du client occupées : 429
   `procedure-generation-tenant-busy` ; file pleine : 503. Dans les deux cas la tâche
   passe en échec. Une tâche échue ou interrompue est annulée et rend sa place.
4. `runAi` interroge GED, web, filtrage et modèle hors transaction, puis enregistre dans
   une seule transaction la procédure, l'entrée `procedure.generated` et la fin de la
   tâche (`TERMINEE`, identifiant de la procédure). Un échec inscrit `ECHEC` avec le type,
   le statut et le message du refus qu'aurait rendu l'appel direct
   (`GenerationFailureAdapter`).
5. L'écran lit `GET /generations/{id}` toutes les 2,5 s jusqu'à l'échéance de la tâche
   (`deadlineAt` − `startedAt` de la réponse, 20 min, plus deux lectures), puis ouvre la
   procédure ou montre le refus final.

Orphelines : échéance de 20 min (`GenerationJob.MAX_DURATION`). Passée, la tâche passe
en `ECHEC` `procedure-generation-interrupted` à la lecture, à la demande suivante du même
compte et par `ProcedureGenerationSweeper` (toutes les 5 min, hors profil `test` ;
`qualitos.procedures.generation.sweep-delay-ms`). L'arrêt ordonné du moteur les passe en
échec tout de suite (`ProcedureGenerationShutdown`). Le verrou optimiste départage le fil
de fond et la lecture qui constate l'échéance.

## Langue de rédaction

`language` (`fr`, `en`, `es`, `de` ; absent = `fr`, inconnu = 400) est un critère de
`POST /generate`, gardé avec les critères en JSONB. `ProcedurePrompts` l'emploie dans
chaque invite, `ProcedureLabel` porte les textes fixes du document et des exports. Le mode
`LOCAL` force `fr`. Voir l'ADR 0174.

## Contrat REST — `/api/v1/procedures`

| Méthode et chemin | Droit | Effet |
|---|---|---|
| `GET /options` | `document.acknowledge` | Listes fermées de la fenêtre |
| `GET /` | `document.acknowledge` | Résumés, plus récents d'abord |
| `GET /{id}` | `document.acknowledge` | Vue complète |
| `POST /generate` | `document.edit` | Mode `LOCAL` : 201, brouillon 0.1. Mode `AI` : 202, tâche `EN_COURS` (`id`, `Location`) ; 409 si le demandeur a déjà une tâche en cours |
| `GET /generations/{jobId}` | `document.edit` | État de la tâche, pour son seul demandeur : `EN_COURS`, `TERMINEE` (`procedureId`), `ECHEC` (`error` : `type`, `status`, `detail`) ; 404 au-delà |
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
`procedure-directory-unavailable` ; pour la génération : 404
`procedure-generation-not-found`, 409 `procedure-generation-running`, 429
`procedure-generation-tenant-busy`, 503 `procedure-generation-saturated`. Les refus de la passerelle IA et de la GED gardent
leurs statuts communs ; dans une tâche en échec, ils reviennent sous le même type.

## Sortie de l'IA et modèle local

Chaque appel à l'IA du module passe un schéma JSON (`ProcedureAiSchemas`) à
`AiGatewayClient.complete(…, responseFormat)`, qui l'envoie dans `response_format` de
`POST /v1/ai/complete`. ai-service le transmet à Ollama en `format` (une grammaire
contraint la sortie) ; Mistral et Anthropic l'ignorent. `response_format` vaut `"json"`
ou un schéma (objet, 4 000 caractères au plus, 422 au-delà) ; absent, rien ne change pour
les autres appelants.

| Appel | Schéma |
|---|---|
| Rédaction | `ProcedureAiSchemas.draft(minSteps, allowedReferences)` : les clés de `ProcedurePrompts.DRAFT_FORM`, au moins `minSteps` étapes (minimum du niveau de détail : 5, 8 ou 11), un retour « non » au plus égal à ce minimum, des références en `enum` des libellés admis (`ProcedureCriteria.allowedReferences()` : référentiels cochés, sinon ISO 9001), au plus autant que de libellés |
| Réécriture d'une section | `ProcedureAiSchemas.section(type)` : titre, type, puis les champs de sa nature |
| Ajout d'une section | `ProcedureAiSchemas.section(null)` : texte, liste ou tableau (`anyOf`) |

`AiProcedureAdapter` lit les clés sans espaces de bord, casse ni accents (`" références"`
vaut `references`), ignore les clés inconnues et refuse deux clés qui se confondent. Pour
une rédaction, il exige objet, domaine, au moins une étape, des lignes à la largeur de
leur tableau (2 colonnes pour définitions et responsabilités, 4 pour risques, indicateurs
et enregistrements), des notes de risque entières de 1 à 5, une activité nommée, une
nature d'étape `action` ou `decision` et un retour « non » entier de 0 au nombre
d'étapes. Il refuse aussi une rédaction qui recopie, à sa place, une valeur d'exemple
de `DRAFT_FORM` (« paragraphe rédigé » dans `objet`, « deux phrases rédigées » dans
`etapes.description`…) : valeur entière comparée sans espaces de bord, casse ni accents.
Tout écart : 502 `procedure-ai-output`, le détail du gabarit recopié nommant la valeur et
le champ. Une section réécrite ou ajoutée garde la lecture de la maquette.

## Contrôles du brouillon de l'IA (ADR 0173)

Après la mise en sections d'une rédaction par l'IA (mode `AI` seulement, avant
`Procedure.draft` et l'empreinte), `ProcedureService` passe le brouillon à
`AiDraftReview.review`, règles pures du domaine :

| Contrôle | Effet |
|---|---|
| Références hors des libellés admis | Écartées (casse, accents et espaces ignorés ; doublons retirés ; libellé exact gardé) et nommées dans une note |
| Référentiel du catalogue fermé non admis cité dans le titre ou une section | Une note par norme, avec ses sections ; texte intact. Motifs tirés des libellés (« AS9100 / EN 9100 » donne deux codes ; « AS 9100 », « AS9100D », « ISO/IEC 27001 » trouvés, « ISO 90011 » non) |
| Décision sans « ? » dans l'activité ni la description, ou dont le « non » n'est pas une étape strictement antérieure (`1 ≤ non < rang`) | Devient une action, « non » à 0, avec une note : étape, changement, raison(s). Aucune étape de retour inventée |
| Décision qui reste et dont la sortie ou la description cite une autre étape que son « non » | Note d'incohérence, rien n'est changé |
| Indicateurs | Une note unique : formule à valider par le relecteur, indicateurs nommés |

Les notes de contrôle commencent par `AiDraftReview.PREFIX` (« Contrôle automatique : »)
et suivent celles de l'IA. Chacune tient dans `ProcedureText.CELL` (citations ramenées à
80 caractères, forme courte au-delà) ; l'ensemble ne dépasse pas `ProcedureText.MAX_ITEMS`
(les dernières notes de l'IA cèdent la place, une note le dit). Le schéma ne peut pas
exprimer « étape antérieure » : il garde `0 ≤ non ≤ minSteps`. Le modèle local et
« Modifier avec l'IA » ne passent pas par ces contrôles.

Fenêtre de contexte Ollama : `OLLAMA_NUM_CTX` (ai-service), 8 192 par défaut, `0` pour
laisser le défaut d'Ollama (4 096 en 0.32.3, qui coupe en silence une invite de
génération avec sources). Délais en préprod : `OLLAMA_TIMEOUT_S` 600 s (ai-service),
`AI_READ_TIMEOUT_MS` 620 000 (moteur, pour tous ses appels à l'ai-service). Plafond des
jetons générés par appel Ollama : `OLLAMA_NUM_PREDICT_MAX` (ai-service), absent par
défaut, 2 300 en préprod. Chaque complétion Ollama est journalisée (`num_predict`,
`prompt_eval_count`, `eval_count`, `done_reason`, durée ; sans invite ni réponse).
Mesures et limites : ADR 0166, « Génération avec le modèle local ».

Recherche web : une requête bâtie sur les critères, plus, si un référentiel est coché,
une requête du seul premier référentiel ; résultats alternés, dédoublonnés, plafonnés
(ADR 0167). L'empreinte du réglage SearXNG, posée par `deploy.sh` sur le pod
(`checksum/settings`), fait redémarrer SearXNG quand son réglage change.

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
- `V200__procedure_generation_jobs.sql` : tâches de génération par l'IA (client,
  demandeur, état, procédure créée, refus, début, échéance, fin, `lock_version`) ; index
  unique partiel « une tâche en cours par demandeur ». Ni la commande ni le contexte
  saisi n'y sont gardés. RLS posée par le socle sur `tenant_id`.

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


`ProcedureTest`, `GenerationJobTest` et `AiDraftReviewTest` (domaine ; ce dernier rejoue le
brouillon PR-MAI-001 de préproduction, reconstitué), `ProcedureServiceTest` et
`ProcedureApplicationHelpersTest` (application), `ProcedureAdaptersTest`,
`ProcedureRepositoryOnPostgresTest` et les bancs `render/`, `grounding/`, `websearch/`,
`generation/` (infrastructure, dont `GenerationJobRepositoryOnPostgresTest` sur
PostgreSQL réel), `ProcedureControllerTest` (web). Front :
`procedures-ia.service.spec.ts` (suivi de la tâche, refus, plafond d'attente) et
`procedure-window.component.spec.ts`.
`ProcedureAdaptersTest` rejoue deux réponses réelles de Lucie-7B
(`src/test/resources/procedure/`, captées en préprod le 2026-12-19) : sans `format`,
refusée ; avec le schéma, refusée pour gabarit recopié. Le passage jusqu'au brouillon
de procédure se vérifie sur le modèle local de la maquette (`LocalProcedureModel`, écrit
à la main), rendu comme une réponse de l'IA : aucune de ses valeurs n'est prise pour un
gabarit.

