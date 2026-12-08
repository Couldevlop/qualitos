# ADR 0152 — La récidive située avant ou après la clôture décide de l'efficacité

- **Statut** : accepté
- **Date** : 2026-12-07
- **Portée** : `apps/api-quality-engine` (`capa/recurrencemeasure`, `nonconformity/recurrence`),
  `apps/web` (`features/capa/pages/capa-effectiveness`)
- **Voisins** : ADR 0081 (portée d'enregistrement), ADR 0108 (verdict d'efficacité
  à trois états), ADR 0150 (le rapport remis ne porte pas le jugement d'efficacité)

## Contexte

Une CAPA se déclare efficace à sa clôture, par la personne qui a mené l'action.
C'est une opinion, datée. Quand le même écart revient, cette opinion doit se
confronter aux faits — et c'est exactement ce que la spécification de la mesure
par récidive demande : un tableau des CAPA déclarées efficaces, les récidives
reçues en face, et une question à trancher.

Le piège est dans la date. Un défaut découvert en décembre sur une pièce
fabriquée en mars ne dit rien de ce qui a été corrigé en juin : la pièce
existait déjà, avec son défaut, avant la correction. Confondre la date du
constat et celle de la fabrication déclarerait inefficaces des CAPA qui ont
tenu — c'est le reproche le plus courant adressé à ce genre de tableau.

## Décisions

### 1. La règle est dans le domaine, pas à l'écran

`RecurrenceEvidence` est une valeur pure, sans Spring ni JPA, qui répond à une
seule question : au vu des jours de fabrication des récidives et du jour de
clôture, quelle réponse d'efficacité est recevable ?

- née **avant** la clôture : seul « oui » est recevable ;
- née **après** : seul « non » l'est, et l'évaluation devient inefficace,
  qu'elle ait déjà été prononcée ou non ;
- le jour de la clôture compte comme « avant » — une pièce sortie le jour même
  n'a pas pu bénéficier d'une disposition prise ce jour-là ;
- les deux à la fois : « après » l'emporte, sinon une récidive ancienne
  disqualifierait une récidive véritable ;
- sans clôture, ou sans jour de fabrication, rien n'est imposé : deviner
  trancherait un verdict sur une invention.

Le service **recalcule** ces preuves à chaque confirmation et ne croit jamais
l'appelant sur ce point. Des cases grisées n'empêchent rien : l'API reste
ouverte, et le même appel rejoué hors de l'écran — un connecteur, un script, la
page rechargée — poserait sinon le verdict que l'écran interdisait.

### 2. Le verdict n'a qu'un écrivain

L'enregistrement passe par `CapaService.verifyEffectiveness`, c'est-à-dire par
la porte de la fenêtre « Évaluations ». Un second chemin aurait fait deux
réponses à une question, avec le droit de juger, les journaux et l'ancrage à
réécrire à l'identique — donc à diverger un jour.

Conséquence assumée : ce service n'accepte le verdict que sur un dossier
**résolu ou clos**, alors que la spécification demande de **lister tous les
statuts**. Les deux tiennent ensemble parce que la ligne paraît quand même, en
disant que la réponse ne peut pas encore être posée. Un dossier encore ouvert
peut porter un « oui » qu'une récidive dément, et c'est le cas le plus frais.

### 3. L'écart d'origine se retrouve par la référence, et par elle seule

Deux chemins mènent d'un dossier à son écart, et ils ne disent pas la même
chose. La colonne `capa_case_id` de l'écart ne se pose qu'à **l'escalade**, qui
refuse un second dossier sur un même écart ; or un écart se résout par
**plusieurs CAPA**, une action par dossier, toutes ouvertes par la porte
ordinaire. Lire cette colonne aurait donc laissé sans écart toutes les CAPA sauf
la première : elles seraient parues « nées d'un audit », sans récidive et sans
contrainte — la mesure aurait été vide **sans rien signaler**, ce qui est pire
qu'une erreur visible.

La lecture retenue est celle que fait déjà le rapprochement de récidive : le
**type de source** et la **référence** que la CAPA porte. Une seule définition
de « l'écart derrière ce dossier » ; deux écrans ne peuvent pas répondre
différemment à la même question.

### 4. La mesure par récidive est soumise à la portée du lecteur

Le tableau cite la référence et le titre de l'écart d'origine, puis ceux de
chaque écart récidivant. C'est un **chemin détourné** vers ces écarts : sans le
droit de « voir toutes les NC », on ne voit que celles qu'on a déclarées, et un
tableau de synthèse qui les nomme quand même contournerait la restriction aussi
sûrement que la fiche. `ReaderScope` (ADR 0081) traverse donc les deux ports
jusqu'aux requêtes — un filtre posé en mémoire laisserait la base rendre les
lignes.

Hors portée vaut **introuvable**, et non « interdit » : un refus distinct
révélerait l'existence du dossier.

### 5. Les exceptions d'un module héritent de celles que le socle traduit

Deux conseils de priorité `HIGHEST_PRECEDENCE` — celui du socle NC et celui d'un
module — se consultent dans un ordre que rien ne fixe. La relecture d'un écart
hors portée rendait un **500** au lieu d'un 404 : le conseil local perdait la
course. `NcRecurrenceNotFoundException` hérite donc de `NcNotFoundException`, et
`NcRecurrenceValidationException` de `NcValidationException`. L'héritage supprime
la course au lieu de parier sur elle.

Symétriquement, un conseil cadré par `assignableTypes` ne voit pas une exception
née ailleurs : le refus de `verifyEffectiveness` est traduit par le conseil du
socle CAPA, prioritaire, et un `@WebMvcTest` tient cette dépendance.

### 6. Le refus se lit, par le canal déclaré

Le message de refus passe par `userMessage` — seul canal affichable (OWASP A09).
Sans lui, l'écran retombait sur « Champs invalides — vérifiez le formulaire », un
conseil faux puisque le formulaire est juste, et la seule information utile — de
quel côté de la clôture la récidive est née — était perdue.

## Conséquences

- Le jour de fabrication est saisi à la déclaration de récidive, visible et
  modifiable en D2, et **absent du rapport 8D remis** (ADR 0150).
- La cellule « Récidives » de la mesure sur fenêtre est **conservée** et partagée
  par les deux tableaux : la recopier aurait fait deux rendus d'un même comptage.
  Le comptage des récidives **déclarées** s'affiche à part — les deux ne disent
  pas la même chose, et les confondre en un nombre ferait un chiffre faux.
- Les colonnes « avant » et « après » sont rassemblées, comme la spécification
  l'autorise : séparées, elles disaient la même chose deux fois.

## Tests d'invariant

- `RecurrenceEvidenceTest` (9) : la règle en JUnit nu, dates littérales jamais
  recalculées par la formule testée.
- `RecurrenceMeasureServiceTest` (14) : ports simulés ; la confirmation
  interdite est refusée **avant** toute écriture, et la portée descend aux deux
  ports.
- `RecurrenceMeasureIntegrationTest` (14) : PostgreSQL ; l'écriture réelle par
  `verifyEffectiveness`, le dossier qui sort du périmètre, le lecteur restreint,
  et **la porte ordinaire** — un dossier dont l'écart ne porte pas
  `capa_case_id`, cas que la lecture précédente manquait en silence.
- `RecurrenceMeasureControllerTest` (7) et `NcRecurrenceControllerTest` (4) :
  chaque refus est traduit — 400 avec `userMessage`, 404 sans révéler, 409 du
  voisin — et jamais 500.
- Front : `capa-effectiveness.recurrence.spec.ts` (13 des 27) : cases grisées
  d'après le serveur, relecture des deux onglets, refus affiché.

## Références

CLAUDE.md §18.3 (Clean Architecture), §20 (Definition of Done), §22 #13.
Spécifications : `docs/CAPA effectiveness recurrence/`, `docs/supplier NC/`.
