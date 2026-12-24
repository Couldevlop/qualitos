# ADR 0175 — Une preuve porte une pièce, et une suggestion porte l'indice du catalogue

- **Statut** : Proposé
- **Date** : 2026-12-24
- **Portée** : `api-quality-engine`, modules `standards`, `standards/evidenceupload` et
  `standards/suggestion` ; `apps/web`, onglet *Mes preuves* et `/standards-suggestions`.
- **S'appuie sur** : ADR 0165 (suggestions de rattachement), ADR 0171 (dépôt depuis
  l'espace d'une norme)

## Contexte

Décision des fondateurs : on doit pouvoir ajouter **réellement** la preuve, et la
suggestion montre l'indice de confiance du lien du catalogue.

Constats dans le code avant cette décision :

- une preuve se liait sans document, sans enregistrement et sans lien ; elle comptait
  pourtant comme prouvée dans l'alignement de la norme ;
- le choix d'un document de la GED et le téléversement n'étaient ouverts qu'au type
  DOCUMENT : un audit ou une formation se liait par une note ;
- la liste montrait l'identifiant technique du document ;
- `ClauseMapping.confidence`, l'indice du catalogue, était lu puis perdu : l'écran ne
  montrait que la confiance de l'IA.

## Décision

1. **Pas de preuve sans pièce.** Le serveur refuse (422,
   `requirement-evidence-without-piece`) une preuve sans référence ni lien. L'écran le dit
   avant l'envoi. Les preuves déjà liées sans pièce restent en base et comptent toujours :
   les retirer est une décision du client.
2. **La pièce vaut pour tout type de preuve.** Document de la GED ou fichier téléversé,
   sous le type choisi (`evidenceType`, facultatif, `DOCUMENT` par défaut).
3. **L'analyse IA reste réservée au type DOCUMENT**, comme le décide l'ADR 0165.
4. **La liste ouvre le document** par son code et son titre. Un document hors de la page
   chargée s'ouvre par « Ouvrir le document ».
5. **Deux confiances, nommées.** « Indice du catalogue » dit combien les deux clauses se
   correspondent ; « Confiance de l'IA » dit combien le document répond à la clause visée.
   L'indice est figé à l'analyse, dans `link_confidence` (migration V203), et inscrit au
   journal d'audit avec la décision. À lien de même type, l'indice le plus haut est gardé.

## Conséquences

- Une suggestion antérieure à V203 n'a pas d'indice : l'écran n'en affiche pas.
- Un client de l'API qui liait des preuves vides reçoit désormais un 422.
