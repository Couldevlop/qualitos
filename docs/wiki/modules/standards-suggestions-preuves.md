# Suggestions de rattachement de preuves

[← Retour à l'index](../README.md) · Route : **`/standards-suggestions`** ·
Menu : *Opérations › Suggestions de preuves*

> Décisions : [ADR 0165](../../adr/0165-suggestions-de-rattachement-de-preuves-entre-normes.md),
> [ADR 0171](../../adr/0171-preuves-deposees-et-analysees-depuis-l-espace-d-une-norme.md).

Une même pièce répond souvent à plusieurs normes : la politique qualité déposée pour
l'ISO 9001 §5.2 peut aussi servir l'ISO 14001 §5.2. Cet écran propose ces réutilisations.
**L'IA propose, vous décidez** : rien n'est compté tant qu'une personne n'a pas validé.

---

## D'où viennent les suggestions

1. Dans la fiche d'une norme adoptée ([Standards Hub](standards-hub.md)), onglet *Mes
   preuves*, liez une preuve de type **DOCUMENT** : choisissez un **document de la GED**,
   ou **téléversez un fichier** qui y entre à ce moment. Laissez cochée la case
   **Analyser avec l'IA**.
2. Juste après, l'IA lit ce document et cherche, dans le catalogue des correspondances,
   les clauses des **autres normes que vous avez adoptées** qui lui sont reliées.
   L'analyse tourne en arrière-plan : sur un long document, elle peut prendre quelques
   minutes, et l'onglet affiche « Analyse IA en cours » jusqu'à son terme, même si vous
   rechargez la page.
3. Les suggestions trouvées s'affichent **dans l'onglet *Mes preuves*** de la norme, où
   vous pouvez décider sur place ; un badge sur l'onglet compte celles en attente. Cet
   écran les rassemble toutes, toutes normes confondues.

Une **image** (photo, capture) ne produit aucune suggestion : l'IA lit le texte d'un
document, elle n'analyse pas les photos. L'image est bien déposée et liée comme preuve,
et l'écran indique que son texte n'a pas pu être lu.

Seuls deux liens du catalogue ouvrent une suggestion : **« Équivalente »** et
**« Couvre »**. Un lien **« Liée »** est trop faible pour proposer une réutilisation :
l'écran l'indique sous la liste (« Aucune suggestion pour : … »).

Le document est lu dans sa version en vigueur (à défaut, la plus récente). Les formats
lus sont le texte saisi dans la GED, le PDF et le Word (`.docx`). Un document très long
n'est lu qu'en partie, et la suggestion le signale.

## Lire une suggestion

Chaque ligne donne le document, la clause d'origine et la clause cible, la confiance et
le verdict :

- **Convient** : le document couvre la clause cible ;
- **Partiel** : il en couvre une partie ; *Ce qui manque* dit quoi.

Le détail montre le type de lien du catalogue et l'**indice du catalogue** (combien les
deux clauses se correspondent), la **confiance de l'IA** (combien le document répond à la
clause visée), l'**état de la
version** lue (par exemple « Version approuvée, signée » quand tous les signataires ont
approuvé), le **Pourquoi**, le **passage du document** sur lequel l'IA s'appuie (avec sa
page pour un PDF) et le lien **Ouvrir le document**. Un passage que l'IA cite mais qui
n'est pas dans le document n'est jamais montré : la suggestion est écartée.

Les suggestions nées avant décembre 2026 n'ont pas d'indice du catalogue : seul le type du
lien s'affiche.

## Décider

Réservé au manager qualité, au directeur qualité et à l'administrateur.

| Geste | Quand | Effet |
| --- | --- | --- |
| **Accepter** | verdict « Convient » | le document devient une preuve de chaque exigence de la clause cible, ou de la seule exigence que le catalogue désigne |
| **Accepter comme partielle** | verdict « Convient » ou « Partiel » | même rattachement, avec une note qui dit ce qui manque |
| **Refuser** | toujours, avec un motif : *Contenu insuffisant*, *Hors périmètre*, *Autre* | rien n'est rattaché |

Chaque décision est tracée dans le journal d'audit : qui, quand, motif, version du
document. Les onglets **Validées** et **Refusées** gardent l'historique.

## Les chiffres en tête

- **En attente de validation**, **Verdict « Convient »**, **Verdict « Partiel »** :
  les suggestions encore à trancher.
- **Prouvé X %** : exigences couvertes par des preuves ÷ exigences, sur les normes
  adoptées (ou sur la norme choisie dans *Norme cible*).
- **+N points possibles** : ce que gagnerait cette part si les suggestions en attente
  étaient acceptées. Une suggestion n'entre pas dans le calcul de conformité tant qu'elle
  n'est pas validée.

## Bonnes pratiques

- Désignez toujours le document de la GED quand la preuve est un document : sans lui,
  aucune suggestion n'est possible.
- Acceptez comme partielle plutôt que d'accepter quand il manque un élément : la note
  le rappellera à l'audit.
- Un refus « Hors périmètre » est utile : il évite qu'on vous repropose la même paire.
