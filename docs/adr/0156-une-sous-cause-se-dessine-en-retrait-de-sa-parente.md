# ADR 0156 — Une sous-cause se dessine en retrait de sa parente

- **Statut** : accepté
- **Date** : 2026-12-10
- **Portée** : `apps/api-quality-engine` (`quality/dmaic/resolution` :
  `ResolutionPorts.CauseLine`, `ResolutionAdapters.Ishikawas`,
  `ResolutionService.fishboneNodes` (nouveau), `ClaimReportFigures`).
  Aucun changement de schéma. L'arête de l'ÉCRAN, dans `features/ishikawa`, est
  hors portée : elle relève de l'ADR 0054 point 5, et son renversement fait
  l'objet d'un ADR distinct.
- **Ne remplace rien.** Aucune décision n'avait été prise sur la hiérarchie des
  causes dans l'arête du rapport DMAIC : voir « Ce que l'ADR 0122 ne dit pas ».

## Contexte

Le rapport client d'une fiche de résolution DMAIC trace l'Ishikawa lié en arête
de poisson. Toutes les causes y arrivaient **au même rang**, et une sous-cause se
dessinait donc en sœur de la cause dont elle découle. Constaté en recette sur
« L'habilitation de l'intérimaire n'est pas vérifiée », dessinée au même niveau
que sa parente.

Ce n'est pas un écart d'esthétique. L'arête **affirmait** une piste
d'investigation indépendante là où il y avait une réponse à la cause du dessus :
sur un document qui part chez le client, c'est une affirmation fausse sur
l'analyse menée.

### La hiérarchie existait, elle était jetée

L'entité `IshikawaCause` porte un `parent` et des `children` depuis toujours, et
`IshikawaDiagram.causes` ramène toutes les causes du diagramme, sous-causes
comprises. La parenté était donc en base, complète.

Elle était perdue en route, à quatre endroits successifs :

1. `ResolutionPorts.CauseLine` ne portait que la catégorie et le libellé ;
2. `ResolutionAdapters.tree()` ne lisait pas `getParent()` ;
3. `ResolutionService.ishikawaFigures` écrivait le rang `1` en dur ;
4. `ClaimReportFigures.layout` regroupait par famille et n'empilait que des
   libellés — sa structure, `Map<famille, List<libellé>>`, n'avait littéralement
   pas de place pour un rang.

`ClaimReport.Node` portait pourtant un champ `depth` documenté comme « le NIVEAU
dans une arête ». Le contenant était prêt ; personne ne le remplissait.

### Ce que l'ADR 0122 ne dit pas

L'ADR 0122 porte une conséquence d'apparence voisine : « les sous-causes ne sont
pas hiérarchisées dans l'arête : la source les livre à plat, et inventer une
hiérarchie absente dessinerait un diagramme que personne n'a construit ».

Sa **portée** est `quality/nonconformity/eightd` : c'est l'arête du rapport 8D,
tracée depuis un instantané scellé dont la source, `EightDSources.Cause`, ne
porte effectivement **aucun** lien de parenté. Pour le 8D, l'énoncé de l'ADR 0122
est donc exact, et le présent ADR ne le renverse pas.

Le rapport DMAIC, lui, lit les données vives par son propre port. Rien n'y
justifiait le rang unique : c'était une limite du code, pas de la donnée.

> **Signalé, non corrigé** : le rapport 8D présente le même défaut à l'écran du
> client, et pour une raison réelle cette fois — sa source ne transporte pas la
> parenté. Le corriger demanderait de la faire entrer dans l'instantané, donc
> de toucher au format scellé. Hors de la portée demandée ici.

## Décision

**Une sous-cause se dessine en retrait de sa parente, et sous la branche de sa
parente.**

1. **La parenté voyage jusqu'au tracé.** `CauseLine` porte `id` et `parentId` ;
   l'adaptateur les lit sur l'entité déjà chargée, sans requête supplémentaire —
   parcourir `getChildren()` coûterait une requête par nœud.
2. **Le rang et l'ordre se décident à l'application**, dans `fishboneNodes`, et
   donc se testent sans base ni Spring. La fonction reprend chaque cause de
   premier niveau puis SA descendance. L'ordre compte autant que le rang : la
   source trie par catégorie puis par date de création, et une sous-cause créée
   après coup se retrouve sinon loin de sa parente, parfois après une autre
   cause de premier niveau.
3. **La famille est celle de la cause de premier niveau**, pour toute sa
   descendance. Une sous-cause porte sa propre catégorie en base ; la suivre
   ferait sauter la sous-cause sur une autre branche, où plus rien ne la
   rattacherait à ce à quoi elle répond.
4. **Le retrait se prend SUR la colonne**, et le repli se mesure sur la largeur
   restante : replier sur la colonne entière puis décaler ferait déborder la
   sous-cause de la largeur même de son retrait. Il est borné à 40 % de la
   colonne — celle d'une arête chargée descend à 38 points, et un retrait non
   borné pousserait le dernier rang d'une descente profonde contre la pointe de
   la branche voisine.
5. **Une amorce relie la sous-cause à sa parente.** Le retrait seul ne suffit
   pas : sur une colonne étroite, deux rangs décalés de sept points se lisent
   comme un alinéa de mise en page, pas comme une filiation. Le trait, lui, dit
   que l'un répond à l'autre.
6. **Une descente ne se coupe pas entre deux plaques.** Quand c'est une
   sous-cause qui ne tient plus dans la plaque en cours, toute la descente
   entamée est reportée, **sa cause de premier niveau comprise** : une plaque qui
   commencerait par une sous-cause montrerait un rang 2 en retrait sous rien,
   amorce partant d'une colonne vide. Le report est **remesuré** avant d'être
   retenu — une plaque reportée sans vérification déborderait de la page. Quand
   c'est une cause de premier niveau qui déborde, la coupure tombe déjà juste
   devant elle et rien n'est reporté.
7. **Aucune cause ne disparaît, quelles que soient les données.** Une sous-cause
   dont la parente est absente de la liste remonte au premier niveau ; une
   parenté qui boucle s'arrête au premier nœud déjà vu, et ce qu'aucune descente
   n'a atteint est repris au premier niveau. Une descente qui ne tient dans
   aucune plaque entière est coupée tout de même. Rien ne garantit cette
   cohérence côté base, et un rapport client qui perd une cause en silence est
   le pire des aboutissements : personne ne le voit, et il engage l'entreprise.

## Conséquences

- ✅ L'arête du rapport dit la vérité sur l'analyse : une réponse n'y est plus
  présentée comme une piste indépendante.
- ✅ Le rang est porté par un champ qui existait déjà (`ClaimReport.Node.depth`),
  partagé avec la descente des 5 pourquoi où il vaut l'ORDRE du barreau. Aucun
  nouveau type dans le contrat du rapport.
- ⚠ Une arête chargée est plus haute : un rang de plus se replie sur une colonne
  plus étroite. Le découpage en plaques absorbe le surcroît, au prix d'une
  plaque supplémentaire sur les diagrammes les plus profonds.
- ⚠ Au-delà du plafond de retrait, les rangs profonds ne se distinguent plus que
  par leur amorce. Assumé : un retrait illimité rendrait le dernier rang
  illisible sur une colonne de 38 points.
- ⚠ Le rapport 8D garde le défaut, pour une raison réelle (source sans parenté).
  Dette signalée ci-dessus, non engagée.

## Tests d'invariant

- `ResolutionServiceTest` — rang 2 d'une sous-cause ; ordre devant une autre
  cause de premier niveau créée entre-temps ; famille de la parente et non la
  sienne ; aucune cause perdue sur une parente absente ou une parenté qui boucle.
  La fixture livre la sous-cause **en dernier**, comme la source le fait : une
  fixture qui les donnerait déjà voisines passerait aussi bien sans le
  reclassement.
- `ResolutionAdaptersTest` — le port livre `parentId`, sur base réelle :
  `getCauses()` est paresseuse et triée par la base, et c'est son contenu même
  qui était en cause. Un faux dépôt aurait rendu l'arbre souhaité, pas celui que
  la base rend.
- `ClaimReportFiguresTest` — aucune plaque ne commence par une sous-cause, sur
  un **balayage** de hauteurs disponibles : la hauteur à laquelle la coupure
  tombe mal dépend du repli, viser une valeur unique reviendrait à parier sur
  l'endroit du défaut. Plus le plafond de retrait, et le cas où la règle cède.
- `PdfBoxClaimReportRendererTest` — l'abscisse du libellé d'une sous-cause est
  plus à droite que celle de sa parente. On **mesure** : les deux libellés
  figurent dans le flux du PDF dans les deux cas, défaut compris, et les lire ne
  prouverait donc rien.

Chaque banc a été vérifié **dans les deux sens** : rouge sur le code fautif,
vert sur le code corrigé. Un banc écrit avec la même méprise que le code ne
protège de rien.
