# ADR 0154 — Le « oui » de l'efficacité est la question posée, non la réponse rendue

- **Statut** : accepté
- **Date** : 2026-12-09
- **Portée** : `capa.effectiveness`, `capa.recurrencemeasure`
- **Remplace** : rien. **Précise** : ADR 0073, 0108, 0131, 0147.

## Contexte

Quatre retours de recette sur l'écran « Efficacité des CAPA » se sont révélés
avoir une seule racine : **deux notions voisines portent presque le même nom**,
et le code les a confondues à trois endroits.

L'entité les distingue pourtant elle-même, en toutes lettres :

- `verificationRequired` — « Une vérification d'efficacité est-elle **EXIGÉE**
  sur ce dossier ? À distinguer de `effectivenessVerified`, qui dit si elle a
  eu lieu. »
- `effectivenessVerified` — « Vérification de l'efficacité du CAPA **après mise
  en œuvre** (true si efficace). »

L'une est la **question** posée à l'ouverture ; l'autre est le **verdict**
rendu des mois plus tard. La mise en garde était écrite à côté du champ. Elle
n'a pas suffi.

## Décision

### 1. Le périmètre d'un écran d'évaluation est la QUESTION, jamais la réponse

Un écran qui sert à juger porte les dossiers **qui attendent un jugement ou qui
en ont reçu un**, c'est-à-dire ceux pour lesquels on a répondu « oui » à
l'évaluation d'efficacité. Il ne se restreint jamais à ceux **déjà jugés**.

La mesure par récidive le faisait : elle sélectionnait `effectivenessVerified`.
Sur quatre dossiers portant la question, un seul s'affichait — le seul déjà
jugé efficace, c'est-à-dire **le seul dont il n'y avait plus rien à
apprendre**. Les trois autres étaient introuvables à l'endroit même où l'on
vient mesurer si la CAPA a tenu, et nul ne pouvait les y juger.

La méthode du dépôt était d'ailleurs documentée pour la question — « les
dossiers dont l'efficacité a été répondue oui, TOUS STATUTS » — et interrogeait
le résultat. **Le nom disait l'intention, le corps faisait autre chose.**

### 2. Un dossier jugé ne sort pas de l'écran qui l'a jugé

Le faire disparaître au moment même du verdict interdit la révision que
l'ADR 0108 autorise. Or la révision est **tout l'objet** de la mesure par
récidive : une récidive née après la clôture dément une efficacité déjà
prononcée, et il faut pouvoir enregistrer ce démenti depuis l'écran qui sert à
le constater.

### 3. « Jugé efficace » est un état, distinct de « clos »

`EvaluationStage.of` sortait de sa branche « résolu » **avant** d'avoir lu le
verdict. Un dossier résolu dont l'efficacité venait d'être jugée repartait donc
en `AWAITING_EVALUATION` : l'écran **réclamait une évaluation déjà faite**,
avec le verdict affiché sur la même ligne. On ne peut pas demander un travail
et en montrer le résultat dans la même phrase sans apprendre au lecteur à ne
plus lire l'écran.

Le cas est normal, non marginal : un verdict porté depuis le 8D juge une
**action** (ADR 0131, 0132) et ne clôt pas le dossier.

D'où `EFFECTIVE_AWAITING_CLOSURE` : jugé, pas clos. Le formulaire y reste
**ouvert**, par la décision 2.

**Seul « efficace » fait exception**, et la raison tient en une phrase : c'est
le seul verdict qui **ne renvoie personne travailler**. « Partiellement
efficace » attendait une action complémentaire, « inefficace » faisait
reprendre l'analyse ; que le dossier soit de nouveau **résolu** signifie que ce
travail est fait, et qu'un nouveau jugement est dû.

### 4. La garde des actions passe AVANT la lecture du verdict

On ne juge pas l'effet d'un travail qu'on n'a pas mené. Un verdict rendu puis
une action ajoutée doit **reverrouiller** le dossier, sans quoi il resterait
« jugé efficace » pendant qu'un travail court encore.

## Conséquences

- La mesure par récidive porte désormais tous les dossiers portant la question,
  **tous statuts confondus**, comme la spécification le demande.
- Un état de plus à l'énumération, donc à traduire et à ordonner dans le
  tableau. Son absence dans un `switch` front se serait affichée « Actions en
  cours » **en silence** : le cas est explicite aux deux endroits concernés.

## Ce que cela apprend sur les bancs

Le banc d'intégration de la mesure par récidive tenait **exactement la même
confusion** : sa fixture s'appelle `capaRepondueOui` et posait
`effectiveness_verified`. Il gardait le défaut qu'il aurait dû attraper.

De même, les bancs du taux d'efficacité passaient `undefined` là où le serveur
rend un `Integer`, donc un JSON `null` : ils tenaient le cas qui ne se produit
pas et manquaient celui qui se produit toujours.

**Un banc écrit avec la même méprise que le code ne protège de rien.** Quand
deux champs voisins portent des noms proches, la fixture doit être relue
contre la définition du champ, pas contre son nom.
