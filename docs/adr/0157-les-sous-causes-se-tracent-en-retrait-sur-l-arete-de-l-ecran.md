# ADR 0157 — Les sous-causes se tracent en retrait sur l'arête de l'écran

- **Statut** : accepté
- **Date** : 2026-12-10
- **Portée** : `apps/web` (`features/ishikawa` : `ishikawa-branches.ts`,
  `components/ishikawa-fishbone/*`, `pages/ishikawa-detail`), et par ricochet
  `features/nc/components/nc-cause-analysis`, qui consomme le même dessin en
  lecture. Aucun changement d'API serveur, aucun changement de schéma.
- **Renverse l'ADR 0054 point 5** (« Sous-causes non tracées sur l'arête : le
  dessin porte le premier niveau et signale par un compteur (« +3 ») qu'une
  cause en cache d'autres ») et la conséquence associée (« Sous-causes réduites
  à un compteur sur l'arête. La hiérarchie complète reste dans les cartes »).
  Le reste de l'ADR 0054 est intact — en particulier le point 6 (RTL en une
  passe), que la présente décision respecte.
- **Ne renverse pas l'ADR 0156**, qui porte sur l'arête du **rapport PDF** côté
  serveur. Les deux décisions convergent, par des moyens distincts.

## Contexte

L'arête de poisson de la page diagramme ne dessinait que les causes de premier
niveau. Une cause qui en portait d'autres l'annonçait par un compteur accolé à
son libellé : « +3 ».

Constaté en recette : **le dialogue « ajouter un sous-pourquoi » se rattachait
toujours à une cause de premier niveau, sans chaînage plus profond.**

Le défaut n'était pas dans le dialogue. `onCauseActivate` résout n'importe quel
rang : il cherche la cause par son identifiant dans `d.causes`, qui contient
l'arbre entier. Le défaut était dans le **dessin**. Le gabarit rend focalisable
et cliquable chaque élément de `bone.causes` ; comme cette liste s'arrêtait au
premier niveau, rien d'autre n'était activable. Une sous-cause n'était donc
atteignable par aucun geste.

### Pourquoi la justification de l'ADR 0054 point 5 ne tient plus

Le point 5 s'appuyait sur une contrepartie explicite, inscrite au point 4 du
même ADR : « Chaque diagramme est accompagné, dans la même page, de la liste ou
des cartes qu'il double : elles portent le texte intégral, **la hiérarchie
complète et toutes les commandes**. » La conséquence le répétait : « La
hiérarchie complète reste dans les cartes. »

**Ces cartes ont été supprimées.** Le gabarit de la page le dit lui-même :
« L'arête, et rien d'autre. Les cartes de branche qui la doublaient disaient
deux fois la même chose. »

Ce qui subsiste de la hiérarchie est un bloc `visually-hidden`, et son propre
commentaire est sans ambiguïté : « **Aucun élément focusable ici** — un bouton
invisible qui reçoit le focus est un piège ; les commandes sont sur la figure. »

L’état atteint était donc le suivant :

| Utilisateur | Peut lire les sous-causes | Peut y accrocher un sous-pourquoi |
| --- | --- | --- |
| À la souris | non | **non** |
| Au clavier | non | **non** |
| Au lecteur d'écran | oui | **non** |

Le compteur « +3 » **annonçait une profondeur que rien ne permettait
d'atteindre**. Le 5 Pourquoi, méthode dont l'intérêt commence au deuxième
pourquoi, s'arrêtait au premier — non par décision, mais par la disparition de
la contrepartie sur laquelle la décision reposait.

## Décision

**Les sous-causes sont tracées, en retrait de leur parente, sur la même
oblique.**

1. **Retrait, pas sous-oblique.** Une arborescence sur une oblique croise ses
   propres traits dès le deuxième niveau — c'était l'objection de l'ADR 0054, et
   elle reste valable. Un décalage du libellé n'ajoute **aucun trait** : le rang
   se lit au retrait, comme dans une liste. Le trait d'attache existant est
   simplement allongé du retrait, de sorte qu'il mène au texte décalé au lieu de
   l'en détacher.
2. **Ordre de lecture.** `toFishboneBranches` aplatit l'arbre en **parcours
   préfixe** : une parente, puis sa descendance, puis la parente suivante. C'est
   cet ordre qui place une sous-cause *sous* la sienne, et non en bas de branche.
3. **Le retrait est compté en caractères et retiré du budget de troncature.**
   La troncature des libellés est budgétée en caractères (`CAUSE_MAX_CHARS`) ;
   décaler le texte sans réduire ce budget ferait sortir une cause profonde de sa
   colonne d'exactement le retrait — et la dernière colonne passerait sous
   l'encart de tête. Deux unités différentes dériveraient l'une de l'autre à la
   première retouche.
4. **Le retrait est plafonné** (`INDENT_CHARS_MAX`). Une chaîne de 5 Pourquoi
   descend à six niveaux ; un retrait proportionnel ne laisserait plus rien à
   lire au bout.
5. **Le compteur « +N » disparaît.** Ce qu'il comptait est à l'écran, cause par
   cause. Le laisser le rendrait faux.
6. **Le RTL reste en une passe** (ADR 0054 point 6). Le retrait est appliqué dans
   le repère logique, avant le miroir : il se reflète donc sans aucune branche
   `if (rtl)`.
7. **La description accessible du SVG est corrigée** : elle annonçait des
   « causes de premier niveau ». Elle annonce désormais les causes, sous-causes
   comprises, et dit que les sous-causes se lisent en retrait.

Le bloc `visually-hidden` est **conservé** : il reste l'équivalent linéaire du
dessin et, lui seul, porte les descriptions de cause.

## Conséquences

- ✅ Une sous-cause est focalisable, nommée et activable **comme sa parente** :
  le 5 Pourquoi se chaîne à tous les rangs, à la souris comme au clavier.
- ✅ La fiche de non-conformité, qui consomme le même dessin, montre désormais
  la hiérarchie entière. Elle reste en lecture : y activer une cause ouvre le
  diagramme, quel que soit le rang cliqué.
- ⚠ **Les branches s'allongent.** La longueur d'une oblique se déduit du nombre
  de causes qu'elle porte ; en inclure la descendance allonge donc la figure.
  C'était déjà le comportement, et l'espacement vertical entre deux causes reste
  d'au moins `CAUSE_STEP`.
- ⚠ **Les libellés profonds sont tronqués plus court**, du retrait. Le nom
  accessible et l'infobulle portent le libellé entier, et le bloc textuel n'en
  tronque aucun.
- ⚠ **La troncature reste approximative** (police proportionnelle) : la largeur
  d'un caractère est une constante du tracé. Elle décale un libellé ; elle ne
  décide d'aucun débordement, dont le budget en caractères se charge.

## Tests d'invariant

- **Le rang est porté et tous les niveaux sont dessinés** :
  `bone.causes.map(c => c.depth)` rend `[1, 2, 3, 4, 5, 6]` sur une chaîne de
  six.
- **Le retrait croît puis plafonne** : l'écart entre le trait d'attache et sa
  pointe croît du rang 1 au rang 4, puis reste égal aux rangs 5 et 6.
- **Le retrait est retiré du budget** : à libellé identique, une cause de rang 4
  est tronquée plus court qu'une cause de rang 1. *Contre-épreuve faite* —
  budget non réduit : « Expected 22 to be less than 22 ».
- **Aucun libellé ne passe sous l'encart de tête**, sur un 8M portant une chaîne
  de six niveaux avec scores, **dans les deux sens de lecture**. La largeur d'un
  caractère y est surestimée (8 px là où le tracé compte 7) : un banc qui
  reprendrait la constante du code ne prouverait que l'égalité de deux
  constantes. *Contre-épreuve faite* — budget non réduit : « LTR — « Gamme de
  mainten… » passe sous l'encart de tête: Expected 1036.14 to be less than or
  equal 1032 », et son équivalent RTL.
- **Deux causes voisines ne se recouvrent pas** : au moins une hauteur de ligne
  d'écart en ordonnée.
- **Une sous-cause émet son propre identifiant** : activer le groupe de rang 2
  émet `sous`, et non l'identifiant de sa racine.
- **Le dialogue se rattache à la sous-cause activée** : sur la page diagramme,
  avec la **vraie** arête et non une doublure, activer le troisième niveau
  d'une chaîne appelle `openAddSubCause` avec `c-3`.
- **Le compteur a disparu** : aucun `.fishbone__sub`, et un trait d'attache par
  cause, sous-cause comprise.
