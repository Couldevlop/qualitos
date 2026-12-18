# ADR 0166 — Rédaction de procédures assistée par l'IA (« Nouveau processus »)

- **Statut** : Proposé
- **Date** : 2026-12-18
- **Portée** : `apps/api-quality-engine` — module `procedure` (`domain/`, `application/`,
  `infrastructure/` dont `render/`, `grounding/`, `websearch/`, `web/`), migrations
  `V194__procedures_redigees.sql` et `V195__procedure_rag_ingestion.sql`,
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
5. **Signature et approbation** : chaque signature exige le second facteur
   (`StepUpGuard`). La dernière signature attendue approuve la procédure ; l'empreinte
   approuvée est alors signée en hybride (contexte `procedure`) puis ancrée (§18.2 #5).
   Un échec du scellement annule l'approbation (transaction du contrôleur).
6. **Droits** (sans nouvelle permission) : rédiger, modifier, valider, désigner et
   solliciter les signataires relèvent de `document.edit` ; lire, exporter, demander une
   modification et signer, de `document.acknowledge`, mais sans `document.edit` on ne voit
   que les procédures qu'on a créées ou qu'on doit signer (404 au-delà, ADR 0081) ;
   verser dans la GED relève de `document.publish`.
7. **Persistance** : table `procedures` (V194), client issu du jeton, RLS posée par le
   socle, code `PR-<préfixe>-NNN` unique par client, verrou optimiste (409), contenu et
   listes en JSONB sous une forme propre à la persistance.
8. **Versement dans la GED** par ses services (`DocumentService`, `DocumentFileService`),
   jamais par ses tables : document de type procédure rangé sous le processus
   documentaire choisi, propriétaire le pilote, version portant le texte du document et
   son PDF ; une version suivante s'ajoute au même document.

## Limite à arbitrer par les fondateurs

La version versée dans la GED reste **en brouillon**. La GED n'admet une version
approuvée qu'au terme de son propre circuit (soumission avec fichier et un à trois
signataires distincts de l'auteur, signature de chacun, publication) ; aucune entrée ne
permet d'y déclarer approuvée une version signée ailleurs. Écrire le statut dans ses
tables contournerait ses invariants. Deux voies, à trancher : faire passer la version par
le circuit de la GED, ou ouvrir dans la GED une entrée qui reconnaisse une approbation
scellée et ancrée hors d'elle. Tant qu'une version de la GED est en brouillon ou en
relecture, un nouveau versement est refusé par la GED (409).

## Alternatives écartées

- **Règles dans le service** : un second appelant les contournerait (§18.3 règle 1).
- **Sérialisation de l'agrégat tel quel en base** : renommer un champ du domaine
  rendrait illisibles les procédures enregistrées.
- **Appel direct d'un fournisseur de modèle** : interdit (§18.2 #4).

## Conséquences

- Nouvelle surface `/api/v1/procedures` ; les exports sont inscrits au journal de la
  procédure, chaque étape métier au journal d'audit chaîné du client
  (`procedure.generated`, `.validated`, `.signatures.requested`, `.signed`, `.approved`,
  `.modification.requested`, `.published`).
- Les courriels de la maquette (demande de signature, demande de modification) sont des
  liens `mailto:` ouverts par l'écran ; le serveur n'en envoie pas.

## Tests d'invariant

- Domaine (JUnit nu) : `ProcedureTest`.
- Application (ports simulés) : `ProcedureServiceTest`, `ProcedureApplicationHelpersTest`.
- Infrastructure : `ProcedureAdaptersTest`, `ProcedureRepositoryOnPostgresTest`
  (PostgreSQL réel), bancs de rendu et d'ingestion existants du module.
- Web : `ProcedureControllerTest` (`@WebMvcTest` : droits, second facteur, forme JSON,
  statuts des refus).

## Références

CLAUDE.md §12, §18.2 #2, #4, #5, §18.3 ; ADR 0081, 0102, 0167.
