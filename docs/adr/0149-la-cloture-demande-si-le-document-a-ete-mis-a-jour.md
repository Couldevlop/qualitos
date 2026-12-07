# ADR 0149 — La clôture demande si le document impacté a été mis à jour

- **Statut** : accepté
- **Date** : 2026-12-02
- **Complète** : ADR 0148 (on n'attend que ce qui existe)
- **Révise** : ADR 0059 (le registre des révisions de PFMEA et de plan de surveillance)

## Contexte

À la clôture d'un écart, deux questions sont posées : cet écart impacte-t-il le
PFMEA du produit ? Le plan de surveillance ? L'ADR 0148 a fait tenir le blocage
sur une **proposition de révision EN ATTENTE**, pour sortir d'un verrou sans
clé : répondre « oui » n'ouvre aucune demande, et un écart sans produit se
retrouvait condamné à ne jamais se clore.

Ce correctif a soldé le verrou, mais il a laissé l'autre bout du problème
ouvert, et l'ADR 0148 le disait lui-même : *« Ce qui n'est pas traité, et qui
reste dû : faire naître une proposition de révision de la réponse d'impact
elle-même. »*

Conséquence observée en recette : **on peut clore un écart en déclarant un
impact sur le PFMEA et sur le plan de surveillance sans que ni l'un ni l'autre
ait bougé.** Les propositions naissent d'événements — création de l'écart,
clôture d'un dossier — et seulement pour un écart rattaché à un **produit**. Un
écart de service, de processus ou de système ne peut donc en produire aucune :
aucune proposition n'est en attente, rien ne retient, et la clôture passe.

Le message gris de la fenêtre annonçait pourtant l'inverse : « la révision du
document désigné devient exigible ». Il était faux dans le cas courant — et
c'est précisément ce décalage entre ce que l'écran promet et ce que le serveur
applique qui laissait passer des écarts non traités.

## Décision

**À chaque « oui » répond une seconde question — le document a-t-il été mis à
jour ? — et c'est « non » qui retient la clôture.**

1. **La clé manquante n'est pas une proposition à accepter.** C'est le
   déclarant qui met le document à jour, puis le dit. La question est celle que
   pose l'auditeur, et elle se répond sans qu'aucun mécanisme n'ait à deviner ce
   qu'une révision viserait quand aucun mode de défaillance ne correspond.
2. **Les deux motifs coexistent, et ne partagent pas de code.** Une proposition
   en attente se lève en la tranchant (`PFMEA_REVISION_REQUIRED`) ; une mise à
   jour manquante se lève en la faisant (`PFMEA_UPDATE_REQUIRED`). Deux gestes
   différents, deux codes différents — c'est la règle même de l'ADR 0148 : un
   écran nomme le geste qui débloque, jamais un autre.
3. **La question est exigée au serveur**, et pas seulement à l'écran : un appel
   direct à l'API contournerait sinon exactement ce qu'on ferme. Elle n'est pas
   posée quand l'impact est « non », et revenir à « non » **efface** la réponse
   d'un essai précédent — la fiche garderait sinon un « oui » sur une question
   que l'écart ne pose plus, et le rapport 8D le lirait.
4. **Le message gris ne s'affiche que s'il est vrai**, c'est-à-dire sur un
   document déclaré non mis à jour, et il nomme le geste : mettre à jour, puis
   le déclarer ici.
5. **`NULL` en base, et non `FALSE` par défaut.** Les écarts déjà clos n'ont
   jamais eu la question posée. Les marquer « non mis à jour » leur prêterait un
   aveu que personne n'a fait, et les bloquerait rétroactivement.

## Conséquences

- Un écart **sans produit** déclaré impactant le PFMEA ne se clôt plus tant que
  la mise à jour n'est pas déclarée. C'est l'exigence IATF 16949, enfin portée
  pour les écarts qui n'ont aucune proposition possible.
- La réponse est **écrite malgré le refus** : un second essai n'a pas à la
  redonner, et c'est elle que l'auditeur vient lire.
- La déclaration est **du déclaratif**, et l'assume : la plateforme ne vérifie
  pas que le PFMEA a réellement changé. Elle rend la question inévitable,
  datée et imputable — ce qu'un audit oppose à quelqu'un.

## Ce qui n'est pas traité, et reste dû

- **Faire naître une proposition de révision de la réponse d'impact elle-même**,
  pour un écart rattaché à un produit. La dette de l'ADR 0148 **reste entière** :
  la présente décision rend la mise à jour exigible, elle ne l'outille pas.
- **Les demandes de révision en attente ne s'affichent pas dans les onglets
  PFMEA et Control Plan du produit**, mais dans un onglet « Révisions » séparé.
  Qui cherche une demande là où le document se lit n'en voit aucune.
- **Un produit `OBSOLETE` reste modifiable** : l'onglet Gamme masque son bouton
  d'ajout, mais `ProductService.addOperation` n'appelle jamais `requireMutable()`
  et le `editable` de l'onglet Control Plan ne regarde que le statut du plan. Le
  correctif qui tient est côté serveur.
