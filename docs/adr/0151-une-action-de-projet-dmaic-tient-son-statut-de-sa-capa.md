# ADR 0151 — Une action de projet DMAIC tient son statut de sa CAPA

- **Statut** : accepté
- **Date** : 2026-12-04
- **Référence** : ADR 0101 (la fiche de résolution DMAIC), ADR 0117 (le statut d'un dossier se déduit de ses actions), ADR 0088 (une CAPA = une action)

## Contexte

Une ligne du plan d'actions d'une fiche de résolution DMAIC — action du plan
d'amélioration, ou action de confinement de la phase « Analyser » — **ouvre son
dossier CAPA** : c'est là que le travail se mène, se trace et se prouve.

Deux statuts vivaient alors côte à côte sans se parler :

- celui de la **ligne**, choisi dans un menu sur la fiche du projet (`À faire`,
  `En cours`, `En revue`, `Close`) ;
- celui du **dossier**, déduit de son action par l'ADR 0117.

Rien ne les liait. On lisait « À faire » sur la fiche du projet et « Faite » sur
le dossier, ou l'inverse, et **rien ne disait lequel croire**. Le rapport client
portait celui de la ligne, c'est-à-dire celui qui n'était adossé à aucun fait.

Deux défauts voisins tenaient à la même racine. L'action n'avait **aucun geste**
sur la fiche du projet : il fallait ouvrir le dossier pour la démarrer ou
l'achever, et on revenait recopier le résultat à la main dans le menu — d'où la
divergence. Et le dossier s'ouvrait sous l'origine `INTERNAL`, « Détection
interne », celle qui n'adosse le dossier à **aucun registre** : sa référence s'y
tapait à la main, et le dossier restait orphelin du projet qui l'avait fait
naître (c'est la raison même pour laquelle cette origine n'est plus proposée à
la création libre).

## Décision

1. **Le dossier décide.** Dès qu'une ligne porte un `capaId`, son statut est
   celui du dossier, recopié à chaque lecture de la fiche, et le menu
   disparaît : le statut se **lit**, il ne se choisit plus. La ligne dit d'où il
   vient, sans quoi on chercherait le menu disparu.
2. **Les deux gestes sont sur la fiche du projet** — « Démarrer », « Terminer » —
   et ils agissent **sur l'action du dossier**, par la route du module CAPA :
   ses règles, ses droits et sa trace restent chez lui. La fiche relit la réponse
   et réaligne la ligne.
3. **Une nouvelle origine, `DMAIC_PROJECT`**, porte le titre du projet en
   référence, comme `QUALITY_OBJECTIVE` porte celle de l'objectif. L'origine
   nomme ce qui a fait naître le dossier, et permet de retrouver depuis le
   registre CAPA les dossiers d'un projet.

La correspondance des codes : `OPEN → À faire`, `IN_PROGRESS → En cours`,
`RESOLVED → En revue`, `CLOSED` et `REJECTED → Close`. Un dossier **refusé** ne
produira rien : la ligne se lit comme close, et c'est le dossier qu'on ouvre
pour en savoir la raison.

## Alternatives

- **Aligner dans l'autre sens** (la ligne pilote le dossier). Écarté : le
  dossier porte la trace, les preuves et les droits ; lui imposer un statut
  depuis une fiche qui ne sait rien de ses règles contournerait l'ADR 0117.
- **Joindre le statut côté serveur, à la lecture de la fiche.** Retenu comme
  cible, écarté pour l'instant : il faudrait un port de lecture du module CAPA
  dans le module de résolution, et le gain — le statut dans le PDF du rapport
  client — ne vaut pas encore ce couplage. **Dette assumée** : tant que
  l'alignement se fait à l'écran, le rapport porte le statut de la ligne tel que
  la dernière lecture l'a laissé.
- **Garder les deux statuts et signaler l'écart.** Écarté : un écran qui annonce
  « ces deux chiffres se contredisent » demande à l'utilisateur de trancher ce
  que le système sait déjà.

## Conséquences

- ✅ Un seul statut par action, et il est adossé à un fait.
- ✅ Les deux gestes du quotidien ne demandent plus de quitter le projet.
- ✅ Les dossiers nés d'un projet DMAIC cessent d'être orphelins.
- ⚠ Une lecture de dossier par ligne liée, à l'ouverture de la fiche. Un dossier
  illisible laisse la ligne sur son dernier statut connu, plutôt que sur un
  blanc.
- ⚠ Les dossiers **déjà ouverts** sous `INTERNAL` le restent : l'origine d'un
  dossier est un fait daté, elle ne se réécrit pas.

## Tests d'invariant

- Le banc de la contrainte de base vérifie que `chk_capa_cases_source` admet
  exactement les valeurs de l'énumération Java — c'est lui qui a attrapé quatre
  fois le même oubli (V135, V168, V180, V187).
- Les bancs de la fiche vérifient que le menu de statut disparaît dès qu'une
  ligne porte un dossier, et que « Démarrer » passe par la route du module CAPA.

## Références

- `DmaicResolutionComponent` (statut, `canStart`, `canComplete`)
- `CapaSourceType.DMAIC_PROJECT`, migration `V187`
- ADR 0101, ADR 0117, ADR 0088
