# ADR 0155 — Une action de projet DMAIC se rouvre, et rouvre son projet

- **Statut** : accepté
- **Date** : 2026-12-09
- **Portée** : `capa`, `dmaic.resolution`
- **Remplace** : rien. **Précise** : ADR 0117, 0135, 0147, 0151.

## Contexte

Le plan d'actions d'une fiche de résolution DMAIC ouvre un **dossier CAPA par
action** (ADR 0135). Le dossier décide de l'état de la ligne (ADR 0117, 0151) :
la fiche lit, elle n'écrit pas.

Deux gestes existaient depuis la fiche — « Démarrer », « Terminer ». Le
troisième manquait : **rouvrir une action terminée trop vite**. Or une action
s'achève souvent sur un constat provisoire, et le relevé de la semaine suivante
peut le contredire ; sans ce geste, la seule issue était d'ouvrir une seconde
CAPA sur le même geste — deux actions là où il n'y en a qu'une.

Le chemin existait pourtant côté serveur, `reopenCase`, mais il était écrit
**pour le 8D** : il exigeait que le dossier vienne d'un écart (`NON_CONFORMITY`,
`EXTERNAL_NON_CONFORMITY`) et que cet écart soit **encore ouvert**. Un dossier
de source `DMAIC_PROJECT` n'a pas d'écart : il était refusé sans condition.

## Décision

**1. L'origine `DMAIC_PROJECT` est reprenable, sans borne d'écart.**

Le garde-fou devient `exigerUneOrigineReprenable` : il laisse passer un dossier
né d'un projet, et conserve l'exigence d'écart ouvert pour tous les autres. La
règle qu'il portait n'est pas relâchée — elle est **traduite** : on ne reprend
pas l'action d'un problème déclaré réglé sans rouvrir d'abord le problème. Pour
un projet DMAIC, le problème est le PROJET, et le point 2 le rouvre.

**2. Rouvrir l'action rouvre le projet qui s'était refermé sur elle.**

Un projet DMAIC se clôt **de lui-même** dès que sa fiche ne retient plus rien,
actions à 100 % comprises. Laisser le projet « terminé » avec une action à
traiter rendrait cette action **inatteignable** : la fiche d'un projet clos ne
s'édite pas. `rouvrirLeProjetDmaicDe` défait donc exactement ce que la clôture
automatique a écrit de plus — l'état et son jour :

| Champ         | Clôture automatique | Réouverture |
| ------------- | ------------------- | ----------- |
| `status`      | `COMPLETED`         | `ACTIVE`    |
| `completedAt` | l'instant           | `null`      |
| `phase`       | `CONTROL`           | inchangée   |

La **phase ne se rembobine pas** : le questionnaire reste complet, c'est une
seule action qui redevient à traiter.

Un projet `ON_HOLD` ou `CANCELLED` n'est pas touché : quelqu'un l'a mis dans cet
état, et ce n'est pas à une action de l'en sortir.

**3. Le projet se retrouve comme le renvoi vers la fiche le fait déjà** : la clé
stable `sourceDmaicProjectId` d'abord, le titre à défaut — et seulement s'il ne
désigne qu'un projet. Sans ce repli, les dossiers ouverts avant que la colonne
existe seraient restés dans l'impasse que le point 2 corrige.

**4. L'achèvement joue dans les deux sens, à la lecture de la fiche.**

Le corollaire indispensable. La ligne portait 100 % et une date de clôture parce
que son action était faite ; l'action ne l'étant plus, elle les rend — sans quoi
la clôture automatique refermerait le projet au premier enregistrement suivant,
sur une action redevenue à traiter.

Et ce qui décide n'est **pas le statut du dossier** mais celui de son **action** :
une mesure d'endiguement est faite alors que son dossier reste « résolu », et un
dossier `REJECTED` se lit comme clos sans que rien n'ait été fait.

## Conséquences

- Le verdict d'efficacité déjà rendu **reste** au journal (ADR 0147) : on lit
  « jugée efficace le 28, rouverte le 2 », pas « jamais jugée ».
- Un avancement saisi à la main **sous** 100 % survit à la réouverture :
  personne ne l'a contredit. Seuls les 100 % posés par l'achèvement sont repris.
- Le rapport client et la fiche ne peuvent plus diverger du registre : les trois
  lisent le même alignement.

## Alternatives écartées

- **Laisser le refus et demander une seconde CAPA** : deux actions pour un seul
  geste, contre l'ADR 0135, et un plan d'actions qui enfle à chaque reprise.
- **Rouvrir l'action sans rouvrir le projet** : l'état demandé est précisément
  celui qu'on ne peut plus atteindre.
- **Rembobiner la phase à `IMPROVE`** : le questionnaire n'a pas été défait ; on
  ferait redemander ce qui est déjà répondu.
