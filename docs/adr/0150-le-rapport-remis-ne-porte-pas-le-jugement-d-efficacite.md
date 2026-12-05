# ADR 0150 — Le rapport remis au client ne porte pas le jugement d'efficacité

- **Statut** : accepté
- **Date** : 2026-12-04
- **Révise** : ADR 0144 (ce que les actions ont produit, sous le D8)
- **Référence** : ADR 0108, ADR 0131 (le verdict d'efficacité, son critère, sa date)

## Contexte

L'ADR 0144 a posé, sous le **D8** du rapport 8D, un tableau « Efficacité des
actions » : une ligne par action jugée, portant sa nature, son verdict et le
jour du jugement. Le raisonnement tenait : le D5 et le D7 disent ce qui a été
**décidé**, le D6 ce qui a été **mené et prouvé**, et aucune des trois ne disait
si cela avait **servi**. Le document se fermait sur une équipe remerciée pour un
résultat qu'il ne nommait pas.

Ce qui a été observé en recette dit l'autre moitié de l'histoire. Le D8 est la
**dernière** rubrique du rapport, celle qu'on remet au client. Le tableau y
inscrivait, en toutes lettres et en dernier mot, « Partiellement efficace » ou
« Inefficace » — un jugement que l'organisation porte **sur elle-même**, et
qu'elle n'a pas à mettre en conclusion de la pièce qu'elle adresse à son client.
Un verdict d'efficacité est de surcroît une donnée **vivante** : il se révise, il
se rejuge, et un verdict d'inefficacité rouvre les actions qu'il condamne
(migration V185). Figé dans un
rapport émis et scellé, il affirme pour toujours un état qui a déjà changé.

La discipline elle-même s'y prêtait mal : le D8 est *« Féliciter l'équipe »*.
Lui faire porter le jugement de performance est un contresens — on remercie et
on sanctionne dans la même rubrique.

## Décision

**Le tableau « Efficacité des actions » est retiré du rapport 8D.** La
discipline D8 ne porte plus que le texte de la reconnaissance, et la
reconnaissance standard quand rien n'a été écrit sur un écart soldé.

Le jugement d'efficacité **n'est pas supprimé** : il reste entier, daté et
nominatif sur le dossier CAPA et sur l'écran d'efficacité, dont c'est le métier
(ADR 0108, ADR 0131). Ce qui change est le périmètre de sa **restitution** : il
se lit chez nous, et non dans le document remis au dehors.

## Alternatives

- **Le garder sous une autre discipline** (D6, par exemple). Écarté : le
  problème n'est pas la place du tableau mais sa présence dans une pièce
  destinée au client, et le D6 est déjà tenu à ce qui a été mené et prouvé.
- **Le garder, mais seulement dans le brouillon.** Écarté : deux documents qui
  diffèrent par leur contenu sous le même titre est précisément ce que la règle
  « ce qu'on prépare doit être ce qui sort » interdit — on ne pourrait plus
  relire un 8D avant de l'émettre.
- **Le rendre réglable par client.** Écarté pour l'instant : aucun client ne l'a
  demandé dans un sens ni dans l'autre, et un réglage de plus sur l'émission
  d'une pièce scellée se paie en recette. À reprendre si la demande vient.

## Conséquences

- ✅ Le document remis se termine sur ce que l'équipe a appris, et sur rien
  d'autre.
- ✅ Un rapport scellé ne fige plus un verdict qui, lui, continue d'évoluer.
- ✅ Le D8 redevient une seule chose : la reconnaissance.
- ⚠ Le lecteur du seul rapport ne sait pas si les actions ont porté. C'est
  assumé : cette question se répond sur le dossier, en regard du critère posé
  avant le jugement — et un chiffre sans son critère ne s'interprète pas.
- ⚠ Les rapports **déjà émis** portent le tableau. Ils ne se réécrivent pas :
  leur empreinte est signée et ancrée.

## Tests d'invariant

Le banc du D8 vérifie que la section ne porte **aucun** tableau, y compris
lorsque le dossier CAPA de l'écart porte des verdicts d'efficacité.

## Références

- `EightDSnapshotAssembler#reconnaissance`
- ADR 0144 (révisée), ADR 0108, ADR 0131
