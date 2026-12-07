# ADR 0147 — La clôture n'attend plus la vérification d'efficacité

- **Statut** : accepté
- **Date** : 2026-11-29
- **Révise** : ADR 0108 (l'évaluation d'efficacité), ADR 0117 (le statut du dossier se déduit de ses actions), ADR 0132 (une action promise n'est close que vérifiée)
- **Complète** : ADR 0135 (le dossier est l'écart, l'action est la CAPA), ADR 0144 (l'efficacité se juge depuis la discipline qui la porte)

## Contexte

Trois règles s'étaient empilées autour de la fermeture d'un dossier.

L'**ADR 0117** fait déduire le statut du dossier de l'état de ses actions, et
s'arrête à `RESOLVED` : `CLOSED` était tenu « hors d'atteinte », réservé au
verdict d'efficacité. L'**ADR 0132** interdisait de clore tant qu'une action
ayant promis une vérification ne l'avait pas obtenue. L'**ADR 0108** faisait du
verdict le seul chemin vers la fermeture.

L'ensemble était cohérent et reposait sur une prémisse fausse : que la
vérification d'efficacité se tient dans la foulée du geste.

Elle ne s'y tient pas. Vérifier qu'une action corrective a produit son effet
demande d'observer le procédé **un à deux mois** après — c'est le sens même du
critère qu'on annonce à l'ouverture (« aucun rebut sur 90 jours »,
« 0 L/h sur trois cycles »). Pendant tout ce temps, le registre gardait ouverts
des dossiers dont le travail était fini, dont les actions étaient toutes
terminées, et dont plus personne n'attendait rien. L'écart, qui attend que ses
dossiers soient clos, restait ouvert avec eux.

La clôture ne mesure pas l'efficacité. Elle constate qu'il n'y a plus rien à
faire.

## Décision

**La clôture intervient quand toutes les actions sont closes. La vérification
d'efficacité ne la retient plus.**

1. Le reflet de l'ADR 0117 va jusqu'à `CLOSED`. Toutes les actions faites et
   aucun autre obstacle, le dossier se ferme de lui-même, comme il passait déjà
   « résolu » tout seul. Il n'affirme alors **rien** de son efficacité :
   `effectivenessVerified` reste nul — « on n'a pas jugé » — et le journal
   inscrit `CLOSED_WITHOUT_VERIFICATION`.
2. **Les autres obstacles tiennent.** Un écart rattaché encore ouvert et un
   objectif qualité dont le KPI n'est pas revenu sous la cible (ADR 0133)
   empêchent toujours. Clore au-dessus d'un constat ouvert déclarerait réglé ce
   que l'écart dit non réglé.
3. **La résolution de l'écart reprend la fermeture.** L'ordre réel est presque
   toujours : terminer les actions, puis résoudre l'écart. À la première étape le
   dossier ne pouvait pas se fermer ; rien, ensuite, ne revenait essayer. Il
   serait resté « résolu » indéfiniment, et l'écart n'aurait jamais pu se clore
   non plus.
4. **Un dossier clos accepte encore son verdict.** Sans cela, la règle 1 ne
   différerait pas la boucle d'efficacité : elle la supprimerait, puisque la
   vérification attendue dans deux mois ne trouverait plus où s'inscrire. Le
   verdict porté après coup ne réécrit pas la date de clôture — le dossier s'est
   fermé quand son travail s'est achevé — et ne journalise pas une seconde
   fermeture : il inscrit `EFFECTIVENESS_CONFIRMED`.
5. **Un dossier clos accepte encore la preuve d'une ACTION**, tant que le
   verdict est dû. Geler les pièces à la fermeture reviendrait à réclamer un
   jugement en retirant de quoi l'étayer — et c'est le blocage par lequel la
   recette a commencé : des actions terminées sans moyen d'attacher le relevé
   qui les justifie. L'ouverture est étroite par choix : le **versement** d'une
   pièce **d'action**, et rien d'autre. Retirer une pièce, et toucher aux
   preuves du dossier lui-même, restent fermés — le travail est fini, et ce qui
   s'ouvre est exactement ce que l'écran offre. La porte se referme avec le
   verdict.
6. **`INEFFICACE` rouvre le dossier ET l'écart.** Constaté deux mois après la
   fermeture, ce verdict dit que le problème n'a pas été réglé : laisser le
   dossier fermé inscrirait au registre le contraire de ce qui vient d'être
   mesuré. L'écart se rouvre avec lui parce que c'est lui, le dossier
   (ADR 0135) — et une action ouverte sous un écart clos est précisément ce que
   le domaine refuse par ailleurs. Un écart `CANCELLED` ou `REJECTED` n'est pas
   repris : il a été écarté, pas traité.
7. **Le dossier clos dont la vérification reste due demeure dans le plan de
   travail.** C'est la condition sans laquelle tout le reste se retourne : rangé
   en « clos, efficace », il sortirait du registre d'efficacité, et la
   vérification attendue disparaîtrait de l'écran qui sert à la réclamer. On
   n'aurait pas différé la boucle, on l'aurait oubliée. D'où l'étape
   `CLOSED_AWAITING_VERIFICATION`, qui ouvre le formulaire au même titre que
   `AWAITING_EVALUATION` et passe en tête de l'urgence : le dossier est fermé, il
   ne reviendra pas de lui-même sous les yeux de qui doit juger.
8. `PARTIEL` garde son effet d'avant : le dossier repart en traitement. Ce cas
   n'a pas été rouvert ici.

## Conséquences

- Un écart se clôt dès que son traitement est fait, sans attendre des semaines
  d'observation. C'était l'objet de la décision.
- La vérification d'efficacité cesse d'être un verrou et devient ce qu'elle est :
  une **mesure différée**, réclamée par le registre d'efficacité et non par
  l'impossibilité de fermer.
- Le code `ACTION_VERIFICATIONS_PENDING` et le motif de blocage `TO_VERIFY` ne
  sont plus émis. Ils restent dans les contrats le temps que les clients
  déployés cessent de les attendre.
- **Aucune reprise des données existantes.** Les dossiers déjà `RESOLVED` ne
  bougeront pas d'eux-mêmes : ils se fermeront au prochain geste sur une de
  leurs actions, ou à la résolution de leur écart.
- Un vérificateur désigné peut, par un verdict `INEFFICACE`, rouvrir un écart
  clos. Le droit de juger est contrôlé avant, et la reprise est journalisée sous
  son nom.

## Alternatives écartées

- **Poser une échéance de vérification à la clôture.** Écartée : elle
  introduirait une date que personne n'a demandée, et le registre d'efficacité
  suffit à porter ce qui reste dû.
- **Faire de la vérification une action du plan.** Elle serait alors comptée
  parmi les actions à clore, et la clôture l'attendrait de nouveau — ce que la
  décision supprime.
- **Laisser `INEFFICACE` consigner sans rouvrir, et ouvrir un nouvel écart.**
  Écartée : le traitement et son échec se liraient dans deux dossiers distincts,
  et le taux de récidive perdrait le lien entre les deux.
