# ADR 0173 — Contrôles du brouillon de procédure rédigé par l'IA

- **Statut** : Proposé
- **Date** : 2026-12-20
- **Portée** : module `procedure` d'`apps/api-quality-engine` : `domain/AiDraftReview`,
  `domain/ProcedureCriteria.allowedReferences`, `application/ProcedureService`
  (rédaction par l'IA seulement), `application/ProcedurePrompts`,
  `infrastructure/ProcedureAiSchemas.draft`, `infrastructure/AiProcedureAdapter`.
- **S'appuie sur** : ADR 0166 (rédaction de procédures assistée par l'IA), ADR 0172
  (Ministral 3 3B en préproduction)

## Contexte

Le 2026-12-20, une rédaction réelle en préproduction (Ministral 3 3B, ADR 0172 ; écran
Maintenance › Maintenance préventive, Support, Standard, **seul ISO 9001 coché**) a
produit le brouillon PR-MAI-001 avec trois sortes de défauts :

1. **Normes non demandées** : les références, l'objet et le domaine citent AS9100 et
   ISO 27001, alors que l'invite limite les références « aux référentiels demandés
   (sinon ISO 9001) ».
2. **Décisions incohérentes** : l'étape 1 (décision, « non » = 1) renvoie à
   elle-même ; l'étape 5 (« non » = 1) dit dans sa sortie « retour en étape 4 » ; les
   étapes 7 et 8 sont marquées décision sans poser de question.
3. **Formule fausse** : disponibilité = « (Disponibilité / Nombre d'interventions
   annuelles) * 100 ».

La lecture existante (ADR 0166) contrôle la forme de la réponse, pas ces points de
fond. Le fondateur a validé quatre garde-fous, sans régénération, sans nouvel écran et
sans changement de modèle.

## Décision

### A. Références limitées aux référentiels autorisés, à la source

- `ProcedureCriteria.allowedReferences()` : les libellés des référentiels cochés, ou
  « ISO 9001 » s'il n'y en a aucun.
- `ProcedureAiSchemas.draft(minSteps, allowedReferences)` : chaque élément de
  `references` est une `enum` de ces libellés, avec `maxItems` égal à leur nombre. Sans
  cette borne, un modèle contraint à une seule valeur pourrait la répéter jusqu'à la
  limite de jetons ; c'est le défaut déjà mesuré avec les chaînes vides (ADR 0166).
  Avec les dix référentiels cochés et 40 étapes, le schéma reste sous les 4 000
  caractères qu'admet ai-service ; un test le vérifie.
- **Après lecture, une référence hors liste est ÉCARTÉE, et non refusée.** La
  comparaison ignore la casse, les accents et les espaces. Une référence admise prend le
  libellé exact, les doublons disparaissent, et une note nomme chaque référence écartée.
  Refuser la réponse entière jetterait une rédaction de plusieurs minutes (463 s mesurées
  en préproduction) pour une seule référence, et la régénération automatique est exclue.
  Le contrôle s'applique dans le domaine (`AiDraftReview`), donc aussi pour un
  fournisseur qui ignore le schéma (Mistral, Anthropic).

### B. Normes non autorisées citées dans le texte : signaler, ne pas couper

Le domaine cherche, dans le titre et dans tous les textes des sections, les codes des
référentiels du catalogue fermé (`ProcedureCatalog.REFERENTIALS`) qui ne sont pas
autorisés. Les motifs se tirent des libellés, un par code : « AS9100 / EN 9100 » donne
AS9100 et EN 9100, « ISO 22000 / FSSC 22000 » donne ISO 22000 et FSSC 22000. La casse et
les espaces sont libres (« AS 9100 »), et un qualificatif après le préfixe est admis
(« ISO/IEC 27001 »). Aucun chiffre ne peut suivre un numéro : « ISO 9001:2015 » et
« AS9100D » sont trouvés, « ISO 90011 » ne l'est pas.

Chaque norme trouvée reçoit une note qui la nomme et liste les sections où elle
apparaît. Le texte n'est pas modifié. Aucun autre référentiel n'est recherché. Sans
référentiel coché, ISO 9001 est le référentiel admis : il n'est pas signalé, comme en A.

### C. Contrôles des décisions

Ce sont des règles pures du domaine (`AiDraftReview.decision`), appliquées à chaque étape
de numéro `n` (à partir de 1) :

- une décision doit poser une question : un « ? » dans son activité ou sa description ;
- son « non » doit renvoyer à une étape strictement antérieure : `1 ≤ non < n`. Une
  étape 1 ne peut donc jamais rester une décision, ni une décision dont le « non » vaut 0.

Une décision qui manque l'une des deux règles devient une **action**, avec un « non » à
0. Aucune étape de retour n'est inventée. Une note dit quelle étape a changé, ce qui a
changé et pourquoi, avec les deux raisons si les deux règles manquent.

Une décision qui reste peut citer, dans sa sortie ou sa description, une autre étape que
son « non » (« retour en étape 4 », « étape n° 3 »). Elle reçoit alors une note
d'incohérence, et rien n'est changé.

L'invite le dit : « "non" = numéro (à partir de 1) d'une étape ANTÉRIEURE, où l'on
revient en cas de réponse négative » et « la formulation d'une décision est une
question, avec « ? » ». Le reste du texte de l'invite et la forme `DRAFT_FORM` ne
changent pas.

Le schéma ne sait pas exprimer « antérieure » : JSON Schema ne relie pas une valeur au
rang de l'élément qui la porte. Il garde donc sa borne (`0 ≤ non ≤ minSteps`), et la
règle se contrôle après lecture.

### D. Formules à valider

Une note unique liste les indicateurs du brouillon et demande au relecteur de valider
leur formule. Un indicateur sans nom est désigné par son rang. Il n'y a pas de seconde
passe d'IA.

### Les notes

- Elles commencent par « Contrôle automatique : », pour qu'on les distingue des notes
  rédigées par l'IA, et suivent celles-ci.
- Chacune tient dans une cellule (`ProcedureText.CELL`, 2 000 caractères). Un texte cité
  est ramené à 80 caractères. Si une liste ne tient pas, la note prend une forme courte
  qui compte les éléments au lieu de les nommer.
- Les notes ne dépassent jamais `ProcedureText.MAX_ITEMS` (100). Si l'IA en a déjà
  écrit trop, ses dernières notes cèdent la place aux contrôles, et une note dit combien
  n'ont pas été reprises.
- Ces deux bornes ont une raison : sans elles, une note de contrôle ferait échouer la
  création d'un brouillon dont la rédaction a duré plusieurs minutes.

### Où les contrôles s'appliquent

- Les contrôles portent sur la **rédaction complète par l'IA** (`GenerationMode.AI`).
  `ProcedureService` les applique après la mise en sections et avant
  `Procedure.draft`, donc avant le calcul de l'empreinte.
- Le modèle local, gabarit écrit à la main, n'y passe pas.
- « Modifier avec l'IA » (réécriture d'une section) n'y passe pas non plus. Cette
  réécriture garde la lecture de la maquette : ni `strictSteps` ni contrôle, et
  `replaceSection` n'a aucun canal de notes. L'appliquer demanderait une décision à
  part.

## Conséquences

- ✅ Les défauts de PR-MAI-001 sont corrigés (décisions) ou signalés (normes, formules)
  dès le brouillon. `AiDraftReviewTest` rejoue ce cas reconstitué.
- ✅ Les règles se testent en JUnit nu : aucun import Spring ni Jackson dans
  `AiDraftReview`.
- ⚠ Un fournisseur qui ignore le schéma rédige ses références librement
  (« ISO 9001:2015 — Exigences »). Elles sont alors toutes écartées et nommées dans une
  note, et la section Références reste vide. L'invite ne demande pas les libellés
  exacts : c'est à arbitrer.
- ⚠ Le convertisseur de grammaire d'Ollama n'a pas été essayé avec ces libellés en
  `enum`, qui contiennent des espaces et « / ». Il accepte déjà `enum` pour la nature
  d'étape et les notes de risque, dans des valeurs d'un seul mot. La rédaction mesurée
  dans l'ADR 0172 précède ce changement.
- ⚠ Une étape convertie en action laisse le logigramme sans retour. Le relecteur
  rétablit la boucle s'il le faut, la note le guide.

## Tests d'invariant

- `AiDraftReviewTest` (domaine, JUnit nu) couvre :
  - le cas PR-MAI-001 : conversions des étapes 1, 7 et 8, note d'incohérence de
    l'étape 5, références écartées, AS9100 et ISO 27001 signalés dans l'objet et le
    domaine, note des formules, brouillon créé ;
  - chaque règle de A à D, les motifs des codes, et les bornes des notes.
- `ProcedureAdaptersTest` vérifie que le schéma porte l'`enum` des références et sa
  borne, que sa taille reste sous 4 000 caractères avec tous les référentiels, et que le
  schéma transmis à la passerelle est celui des références admises.
- `ProcedureServiceTest` vérifie qu'une rédaction par l'IA reçoit les références admises
  et passe les contrôles, et que le modèle local n'y passe pas.

## Références

- CLAUDE.md §12 (l'IA suggère, l'humain décide), §18.2 #13, §18.3.
- ADR 0166, ADR 0172.
