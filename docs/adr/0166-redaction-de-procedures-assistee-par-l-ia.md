# ADR 0166 — Rédaction de procédures assistée par l'IA (« Nouveau processus »)

- **Statut** : Proposé
- **Date** : 2026-12-18
- **Portée** : `apps/api-quality-engine` — module `procedure` (`domain/`, `application/`,
  `infrastructure/` dont `render/`, `grounding/`, `websearch/`, `generation/`, `web/`),
  migrations `V194__procedures_redigees.sql`, `V195__procedure_rag_ingestion.sql` et
  `V200__procedure_generation_jobs.sql`,
  `aigateway/AiGatewayClient` (appels `websearch/procedure`, `rag/ingest`, `rag/query`)
- **S'appuie sur** : ADR 0081 (hors de portée = 404), ADR 0102 (fournisseur IA épinglé
  par client, échec fermé), ADR 0167 (recherche web à sens unique), ADR 0046 et 0049
  (RAG par client), le scellement hybride et l'ancrage déjà employés par le rapport 8D
  et le plan de surveillance

## Contexte

Décision des fondateurs : la section « Analyses IA » reçoit une fenêtre « Nouveau
processus » qui fait rédiger une procédure documentée à partir de listes fermées
(catégorie, sous-catégorie, type, niveau de détail, secteur, référentiels, fonction du
pilote) et d'un contexte libre. La maquette validée fixe le document produit (sections,
organigramme, diagramme tortue, logigramme, historique, approbation), son cycle de vie
(brouillon → validé → signatures → approuvé, demande de modification), ses exports Word
et PDF, et le versement dans la GED (« Valider et créer le processus »).

## Décision

1. **Module en quatre couches** (§18.3). L'agrégat `Procedure` porte toutes les règles de
   la maquette : invalidation de la validation et des signatures à toute modification du
   contenu, version mineure suivante (`1.1`) ouverte par une modification après
   approbation, version majeure suivante à l'approbation, pilote signataire obligatoire en
   première ligne, signature réservée au compte désigné, sur l'empreinte SHA-256 qu'il a
   lue, nom saisi égal au nom du signataire, case de certification cochée.
2. **Une demande de modification sur une procédure approuvée** ouvre la version mineure
   suivante, comme toute modification après approbation : la version approuvée reste dans
   l'historique, avec son empreinte scellée et ancrée. La maquette n'interdit pas cette
   demande sur une procédure approuvée ; elle ne réécrit pas non plus la version approuvée.
3. **Le rédacteur peut signer** s'il est désigné, et désigner d'autres signataires,
   obligatoires ou optionnels (décision des fondateurs).
4. **Génération** par la passerelle IA seule (§18.2 #4, ADR 0102), sortie JSON de la forme
   demandée par l'invite de la maquette, validée champ par champ : une forme inattendue
   fait refuser la réponse (502), un champ absent vaut vide. Trois sources, toutes
   montrées à l'utilisateur (§22 #13) : les normes adoptées par le client, cinq passages
   de sa GED (corpus RAG des versions publiées, ingestion incrémentale, V195), une
   recherche web à sens unique (ADR 0167). Les sources entrent dans l'invite délimitées,
   comme données. Une source muette rend une liste vide ; l'IA, elle, échoue fermé. Le
   mode « modèle local » produit le document générique de la maquette sans aucun appel.
   - Les passages de la GED sont lus par `/v1/ai/rag/retrieve`, qui ne rédige aucune
     réponse : la GED ne part chez le fournisseur que dans l'invite de rédaction.
   - Chaque bloc de source est filtré seul (`/v1/ai/guard/screen`, filtre anti-injection
     même que celui de la complétion) : une source suspecte est écartée, la génération se
     poursuit, le nombre écarté est inscrit au journal. Filtrage indisponible : aucune
     source extérieure n'entre dans l'invite.
   - L'alimentation du corpus se fait en arrière-plan (un fil, file bornée, une par
     client), version par version ; un échec est réessayé après 15 min, délai doublé à
     chaque échec, abandonné après 6 tentatives (V197).
   - Les gestes qui appellent l'IA (rédiger, réécrire ou ajouter une section) n'ouvrent
     pas de transaction autour du modèle : le service n'en ouvre une que pour écrire.
   - **La rédaction par l'IA est une tâche de fond** (V200). Mesuré en préprod : un client
     dont le fournisseur est un modèle local sur CPU attend environ 91 s la réponse de
     `/v1/ai/complete`, l'ingress coupe à 60 s (504, « Erreur serveur ») et le moteur
     termine l'appel dans le vide. `POST /api/v1/procedures/generate` en mode IA valide
     les critères et le rédacteur dans la demande (400 et 503 annuaire immédiats), inscrit
     la tâche dans une transaction courte, la confie au fil de fond et répond **202** avec
     son identifiant (en-tête `Location`). `GET /api/v1/procedures/generations/{id}` rend
     `EN_COURS`, `TERMINEE` avec l'identifiant de la procédure créée, ou `ECHEC` avec le
     refus qu'aurait rendu l'appel direct (type de problème, statut, message :
     `procedure-ai-output`, `ai-gateway-unavailable`, garde-fous IA…). Une exception
     imprévue reçoit `procedure-generation-failed` et un message fixe. Le modèle local,
     immédiat, reste synchrone (201 et la procédure).
   - Avant toute inscription, la demande passe les garde-fous IA du client (débit, quota,
     disjoncteur, OWASP LLM04) : un refus (429, 503) ne prend aucune place ; une
     demande admise compte pour une unité de débit et de quota.
   - Le fil de fond (4 fils, file de 16 demandes ; au-delà 503
     `procedure-generation-saturated`) borne chaque client à 2 places, en cours et en
     file confondues (au-delà 429 `procedure-generation-tenant-busy`) : un client ne
     sature pas le fil des autres. Une tâche échue ou interrompue est annulée : retirée
     de la file, son fil interrompu, sa place rendue. Le fil pose le client et le
     contexte de sécurité de la demande pour la durée du travail, puis les retire. Le client et l'acteur sont lus au
     moment de la demande. GED, web, filtrage et modèle répondent hors transaction ; la
     procédure, son entrée `procedure.generated` et la fin de la tâche s'écrivent dans une
     seule transaction courte. Une tâche qui n'est plus en cours à ce moment annule
     l'écriture : aucune procédure n'apparaît après un échec annoncé.
   - Une tâche n'est lisible que par son demandeur, chez son client (404 sinon, ADR 0081),
     avec `document.edit` comme la génération. Une seule tâche en cours par demandeur
     (index unique partiel, 409 `procedure-generation-running`) ; le modèle local n'est
     pas retenu par elle.
   - Une tâche porte une échéance de 20 min, au-delà de la somme des appels d'une
     rédaction, chacun borné par le délai de lecture de la passerelle (260 s). Passée, la
     tâche encore en cours est orpheline et passe en `ECHEC`
     (`procedure-generation-interrupted`) : à la lecture, à la demande suivante du même
     compte, et par un balayage toutes les 5 min. L'arrêt ordonné du moteur la passe en
     échec tout de suite. Le verrou optimiste départage le fil de fond et la lecture qui
     constate l'échéance.
   - L'écran interroge l'état toutes les 2,5 s, au plus 5 min. Fermer la fenêtre cesse
     d'attendre sans rien annuler : la procédure paraît dans « Procédures en cours ».
5. **Signature et approbation** : chaque signature exige le second facteur
   (`StepUpGuard`). La dernière signature attendue approuve la procédure ; l'empreinte
   approuvée est alors signée en hybride (contexte `procedure`) puis ancrée (§18.2 #5).
   Le message signé est `procedure:{client}:{procédure}:{version}:{sha256}` (UTF-8) ;
   l'ancrage reçoit l'empreinte SHA-256 du contenu approuvé. L'approbation s'enregistre avant
   le scellement, pour qu'une copie périmée (409) soit refusée avant tout ancrage. Un
   échec du scellement annule l'approbation (transaction du contrôleur). Les signataires
   ne changent plus une fois les signatures demandées ni après l'approbation (409).
6. **Droits** (sans nouvelle permission) : rédiger, modifier, valider, désigner et
   solliciter les signataires relèvent de `document.edit` ; lire, exporter, demander une
   modification et signer, de `document.acknowledge`, mais sans `document.edit` on ne voit
   que les procédures qu'on a créées ou qu'on doit signer (404 au-delà, ADR 0081) ;
   verser dans la GED relève de `document.publish`.
7. **Persistance** : table `procedures` (V194), client issu du jeton, RLS posée par le
   socle, code `PR-<préfixe>-NNN` unique par client, verrou optimiste (409), contenu et
   listes en JSONB sous une forme propre à la persistance. L'enregistrement du contenu
   porte la version lue (`lockVersion`, 400 s'il manque) : une copie périmée est refusée
   (409). La liste ne lit que les colonnes de résumé.
8. **Versement dans la GED** par ses services (`DocumentService`, `DocumentFileService`),
   jamais par ses tables : document de type procédure rangé sous le processus
   documentaire choisi, propriétaire le pilote, version portant le texte du document et
   son PDF ; une version suivante s'ajoute au même document. La version arrive approuvée
   et publiée, avec la preuve de son approbation scellée (ADR 0168).

## Limite à arbitrer par les fondateurs — tranchée (ADR 0168)

La version versée dans la GED restait **en brouillon** : la GED n'admettait une version
approuvée qu'au terme de son propre circuit. Les fondateurs ont retenu la seconde voie :
la GED ouvre une entrée qui reconnaît l'approbation scellée et ancrée dans « Nouveau
processus ». Elle vérifie le sceau (signature hybride, empreinte recalculée sur le contenu
approuvé, ancrage) avant tout dépôt, puis approuve et publie la version et conserve la
preuve ; le rédacteur peut avoir signé seul. Voir l'ADR 0168.

## Génération avec le modèle local (Ollama)

Mesuré en préprod le 2026-12-19 (Ollama 0.32.3, Lucie-7B-Instruct v1.1 Q4_K_M, CPU),
invite de génération sans source : sans contrainte de forme, la réponse n'est pas du
JSON (`"durée de conservation":5 ans`), ses clés commencent par une espace
(`" titre"`), ses paragraphes et lignes sont des objets ; elle est refusée (502).

- **Sortie contrainte.** Chaque appel transmet un schéma (`ProcedureAiSchemas`) dans
  `response_format` de `/v1/ai/complete` ; l'adaptateur Ollama le passe en `format`,
  Mistral et Anthropic l'ignorent. Rédaction : le schéma de la procédure. Réécriture
  d'une section : celui de sa nature, aux clés que montre l'invite. Ajout d'une
  section : texte, liste ou tableau (`anyOf`). Avec le schéma, l'invite de rédaction
  rend un JSON valide aux clés exactes (902 jetons, 176 s). Les bornes (`minItems`,
  `maxItems`, notes de risque de 1 à 5) sont nécessaires : sans elles, le modèle
  répétait `""` jusqu'à la limite de jetons. `maxLength` n'est posé que sur le titre :
  Ollama refuse la grammaire dès `maxLength` 2000.
- **Retour « non ».** Un schéma JSON ne lie pas une valeur à la longueur d'un tableau,
  et, à l'essai, `prefixItems` a fait produire à Ollama tous ses éléments. La lecture fait foi
  (`0 ≤ non ≤ n`) : le schéma impose au moins le minimum d'étapes du niveau de détail
  demandé (5, 8 ou 11) et borne « non » à ce minimum. Un retour conforme au schéma
  passe donc toujours la lecture ; en contrepartie, une décision ne peut renvoyer
  au-delà de cette étape.
- **Lecture tolérante sur la forme, stricte sur le fond.** Les clés sont lues sans
  espaces de bord, casse ni accents ; une clé inconnue est ignorée ; deux clés qui se
  confondent font refuser la réponse. La rédaction exige, quel que soit le fournisseur :
  objet, domaine, au moins une étape ; la largeur de chaque ligne de tableau ; gravité
  et probabilité entières de 1 à 5 ; une activité nommée, une nature d'étape `action`
  ou `decision` et un retour « non » entier de 0 au nombre d'étapes. Les autres champs
  absents valent vide (un titre vide prend le libellé de la sous-catégorie). La
  réécriture et l'ajout d'une section gardent la lecture de la maquette.
- **Gabarit recopié.** Une rédaction qui reprend, à la place où l'invite la montre, une
  valeur d'exemple de la forme demandée (`ProcedurePrompts.DRAFT_FORM` : « paragraphe
  rédigé », « deux phrases rédigées », « point à faire confirmer par le relecteur »…)
  est refusée (502 `procedure-ai-output`, le détail nomme la valeur et le champ). La
  comparaison porte sur la valeur entière, sans espaces de bord, casse ni accents ; les
  nombres et la nature d'étape ne sont pas des exemples. La réponse contrainte mesurée
  en est un cas : son objet vaut « Paragraphe rédigé ».
  Mesure refaite avec le schéma final et l'invite exacte (niveau Standard : « 8 à 10
  étapes » ; les deux premières mesures demandaient « 6 à 8 étapes ») : 286 s,
  1 371 jetons, 8 étapes toutes `action` ; objet, domaine et chaque liste de la tortue
  commencent encore par « Paragraphe rédigé ». Cette réponse est refusée : avec ce
  modèle, la génération échoue, explicitement, au lieu de livrer le gabarit.
- **Fenêtre de contexte.** Ollama charge le modèle à 4 096 jetons et coupe en silence
  une invite plus longue : une invite de 19 967 caractères (plafond du garde IA du
  moteur : 20 000) compte 5 304 jetons, Ollama n'en lisait que 2 051. ai-service demande
  désormais `num_ctx` = 8 192 (`OLLAMA_NUM_CTX`, `0` pour le défaut d'Ollama) : une
  invite au plafond y laisse environ 2 900 jetons de sortie. Mémoire : Lucie-7B chargée
  à 8 192 occupe 5 127 Mio (mesure du fondateur sur l'Ollama de l'hôte) ; à 4 096,
  `/api/ps` donnait 4 717 553 909 octets (4 499 Mio) en préprod.
- **Délai.** Rédaction mesurée : 176 s puis 286 s sans source ; lire une invite au plafond prend
  176 s de plus. En préprod, `OLLAMA_TIMEOUT_S` passe de 240 à 600 s et le délai de
  lecture du moteur vers l'ai-service (`AI_READ_TIMEOUT_MS`, pour tous ses appels) à
  620 s, au-dessus, pour que l'ai-service abandonne le premier. La génération tourne en
  tâche de fond, sous l'échéance de 20 min de la tâche.
- **Rédaction qui dépasse le délai (recette du 2026-12-19).** Une tâche démarrée à
  19:33:47 a échoué à 19:43:53 : `POST /api/generate` coupé par l'ai-service à 600 s,
  invite de 730 jetons, 2 343 jetons déjà générés à 4,1 jetons/s, génération non
  terminée. Son texte n'est pas conservé : une répétition n'y est ni établie ni
  exclue. Mesures refaites le même soir sur l'invite exacte de la rédaction Standard
  sans source (670 jetons, schéma de `ProcedureAiSchemas`, `num_ctx` 8 192) : 1 696
  jetons en 417 s, arrêt `stop`, sans répétition ; 1 391 jetons en 303 s, arrêt
  `stop`. Une autre rédaction lancée en préprod entre les deux : 1 795 jetons en 425 s.
  L'hypothèse d'une boucle jusqu'à la limite de jetons n'est donc pas confirmée : la
  longueur d'une rédaction complète varie (1 371 à 1 795 jetons mesurés, au moins
  2 343 pour la tâche en échec), et le débit (4,07 à 4,61 jetons/s) ne laisse générer
  qu'environ 2 300 jetons en 600 s. Les deux réponses mesurées recopient encore
  « Paragraphe rédigé » : elles seraient refusées.
  - ai-service journalise chaque complétion Ollama : `num_predict` envoyé,
    `prompt_eval_count`, `eval_count`, `done_reason` et durée ; en échec, la durée et
    la nature de l'erreur. Ni l'invite ni la réponse.
  - `OLLAMA_NUM_PREDICT_MAX` borne `num_predict` par déploiement (absent : aucune
    borne). Préprod : 2 300, soit (600 − 29 s de chargement et de lecture à froid) ×
    4,07 jetons/s, au-dessus de toutes les rédactions complètes mesurées. Il ne
    sauve pas une rédaction trop longue : il la fait s'arrêter d'elle-même
    (`done_reason` « length »), et la réponse tronquée est refusée comme non
    exploitable au lieu d'une passerelle « indisponible ». Une invite longue (sources
    au plafond) laisse moins de temps que la borne.
  - L'écran attend la tâche jusqu'à son échéance, que la réponse donne
    (`deadlineAt`, 20 min après `startedAt`), plus deux lectures : il voit l'échec
    final au lieu de cesser d'attendre au bout de 5 min.

## Alternatives écartées

- **Règles dans le service** : un second appelant les contournerait (§18.3 règle 1).
- **Sérialisation de l'agrégat tel quel en base** : renommer un champ du domaine
  rendrait illisibles les procédures enregistrées.
- **Appel direct d'un fournisseur de modèle** : interdit (§18.2 #4).

## Conséquences

- Nouvelle surface `/api/v1/procedures` ; chaque étape métier est inscrite au journal
  d'audit chaîné du client (`procedure.generated`, `.content.updated`,
  `.section.ai-edited`, `.section.added`, `.signatories.updated`, `.validated`,
  `.signatures.requested`, `.signed`, `.approved`, `.modification.requested`,
  `.exported`, `.published`). Un export n'écrit rien dans la procédure.
- Les courriels de la maquette (demande de signature, demande de modification) sont des
  liens `mailto:` ouverts par l'écran ; le serveur n'en envoie pas.

## Tests d'invariant

- Domaine (JUnit nu) : `ProcedureTest`, `GenerationJobTest`.
- Application (ports simulés) : `ProcedureServiceTest`, `ProcedureApplicationHelpersTest`.
- Infrastructure : `ProcedureAdaptersTest`, `ProcedureRepositoryOnPostgresTest`
  (PostgreSQL réel), bancs de rendu et d'ingestion existants du module ;
  `GenerationJobRepositoryOnPostgresTest` (PostgreSQL réel : une tâche en cours par
  demandeur, verrou optimiste, balayage), `GenerationJobRepositoryAdapterTest`,
  `BackgroundGenerationExecutorTest` (contexte posé puis retiré, file bornée, places
  par client, annulation), `AiGuardGenerationAdmissionTest`,
  `GenerationFailureAdapterTest` (type, statut et message identiques à ceux des
  gestionnaires, exception par exception), `ProcedureGenerationLifecycleTest`.
- Web : `ProcedureControllerTest` (`@WebMvcTest` : droits, second facteur, forme JSON,
  statuts des refus).

## Références

CLAUDE.md §12, §18.2 #2, #4, #5, §18.3 ; ADR 0081, 0102, 0167.
