# ADR 0148 — On n'attend que ce qui existe

- **Statut** : accepté
- **Date** : 2026-11-29
- **Révise** : ADR 0059 (le registre des révisions de PFMEA et de plan de surveillance)
- **Complète** : ADR 0133 (l'écart sur objectif qualité), ADR 0147 (la clôture n'attend plus la vérification d'efficacité)

## Contexte

Trois écrans demandaient un geste que le serveur refusait, ou attendaient une
chose que rien ne pouvait produire. Ce sont trois symptômes d'une même erreur :
**annoncer une attente sans vérifier qu'il y a quelque chose à attendre.**

### 1. L'impact PFMEA déclaré, et le verrou sans clé

À la clôture d'un écart, deux questions sont posées : cet écart impacte-t-il le
PFMEA du produit ? Le plan de surveillance ? Répondre « oui » posait un motif
de blocage — `PFMEA_REVISION_REQUIRED`, `CONTROL_PLAN_REVISION_REQUIRED` — levé
seulement par une **demande de révision ACCEPTÉE**.

Or la réponse ne crée aucune demande. Les deux seuls producteurs sont des
déclencheurs d'événements : `NcRevisionTrigger`, à la **création** de l'écart,
et `CapaRevisionTrigger`, à la **clôture d'un dossier** — tous deux inopérants
si l'écart n'est rattaché à **aucun produit**, ce qui est le cas de la plupart
des écarts de service, de processus ou de système.

Conséquence : sur un tel écart, répondre « oui » le condamnait. Aucun geste de
la plateforme ne pouvait produire la demande à accepter. La seule sortie était
de revenir **mentir sur la réponse** — exactement ce que la question cherchait
à établir honnêtement.

### 2. « Clôturez-la », répondait « non »

Le bandeau de l'écart affichait, pour `CAPA_CASES_UNSETTLED` : « 1 action n'est
pas clôturée. **Clôturez-la** pour pouvoir clôturer cet écart. » Le clic
répondait : « 1 non-conformité liée est encore ouverte. »

Les deux sont justes, et ils se mordent la queue : une action ne se clôture pas
tant que l'écart qui l'a ouverte court, et l'écart attend que ses actions soient
closes. L'ordre réel est l'inverse — on **résout** l'écart, et ses actions dont
le geste est fait se clôturent alors d'elles-mêmes (`fermerLesDossiersDe`,
ADR 0147). Le bandeau nommait le mauvais geste.

### 3. Le verdict refusé sans l'avoir dit

Un dossier né d'un objectif qualité ne se déclare efficace que quand le KPI est
revenu sous la cible sur la durée que l'objectif s'est donnée (ADR 0133). Le
serveur le tient, et il chiffre ce qui reste à tenir dans le motif
`OBJECTIVE_RECOVERY_PENDING`.

Mais l'écran ne connaissait pas ce code : l'union `ClosureBlockerCode` du front
ne le portait pas, et la fiche retombait sur « Un prérequis de clôture n'est pas
satisfait ». Le seul obstacle qu'on ne peut pas lever par un geste — il faut
**attendre** — était aussi le seul que l'écran ne savait pas nommer. La fenêtre
de verdict, elle, proposait les trois boutons à égalité : on choisissait
« Efficace », on enregistrait, et le refus arrivait après coup.

## Décision

**Un écran n'annonce une attente que s'il existe quelque chose à attendre, et il
nomme le geste qui débloque — jamais un autre.**

1. **Le blocage de révision tient sur une proposition EN ATTENTE**, et non sur
   l'absence d'acceptation. `NcRiskRevisionsPort` gagne
   `pfmeaRevisionPendingFor` et `controlPlanRevisionPendingFor`. Une proposition
   acceptée ne retient rien (la leçon est tirée) ; une proposition rejetée non
   plus (la décision est prise) ; **l'absence de proposition ne retient rien**,
   car il n'y a rien à trancher. La réponse d'impact reste écrite, datée,
   imputable, et part au rapport : c'est le blocage qui disparaît, pas le
   constat.
2. **Le bandeau de l'écart dit « Résolvez cet écart »** pour
   `CAPA_CASES_UNSETTLED`, et explique que l'action dont le geste est fait se
   clôture alors d'elle-même.
3. **`OBJECTIVE_RECOVERY_PENDING` est nommé à l'écran**, avec le nombre de
   périodes restantes, et la fenêtre de verdict **éteint « Efficace »** tant
   qu'elles ne sont pas tenues — en disant pourquoi, avant le clic. Les deux
   autres verdicts restent ouverts : constater qu'une action n'a pas produit son
   effet n'attend aucune période, et c'est ce constat que la boucle
   d'amélioration a besoin d'écrire pour repartir.

En complément, la référence de source d'un dossier né d'un objectif —
`objective:<id>:<niveau>:<période>` — cesse de s'afficher brute. C'est une clé
de liaison : on n'en montre que le niveau et la période. La clé ne bouge pas en
base.

## Conséquences

- Un écart sans produit déclaré impactant le PFMEA **se clôture** ; la réponse
  reste lisible sur sa fiche et dans son rapport 8D.
- Un écart rattaché à un produit, pour lequel une révision a été proposée,
  **reste retenu** jusqu'à ce que quelqu'un tranche. C'est l'exigence IATF, et
  elle est désormais portée par le seul cas où elle a un sens.
- **Ce qui n'est pas traité, et qui reste dû** : faire naître une proposition de
  révision de la réponse d'impact elle-même, pour un écart rattaché à un
  produit. C'est le chemin complet, et il demande de décider ce qu'une
  proposition vise quand aucun mode de défaillance ne correspond. Tant qu'il
  n'est pas pris, la réponse « oui » sur un écart avec produit mais sans
  proposition n'entraîne aucune révision — elle reste un constat écrit.
