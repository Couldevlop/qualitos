# ADR 0177 — Un lien du catalogue désigne une clause ou une exigence

- **Statut** : Proposé
- **Date** : 2026-12-25
- **Portée** : `api-quality-engine`, module `standards/suggestion` ; catalogue
  `norm_clause_mapping` (migration V205).
- **S'appuie sur** : ADR 0165 (suggestions de rattachement), ADR 0175 (indice du catalogue)

## Contexte

Une preuve posée sur l'ISO 9001 §8.5.2 n'était jamais proposée pour l'AS9100 §8.5.2, alors
que la clause est la même. Deux causes :

- le catalogue ne portait aucun lien entre ces deux §8.5.2 ;
- les normes ne sont pas découpées de la même façon. Dans le catalogue, « 8.5.2 » est une
  **exigence** de la clause 8.5 pour l'ISO 9001 et une **clause** pour l'AS9100. Le module
  ne lisait que des codes de clause : la preuve ISO 9001 y devenait « 8.5 », et un lien vers
  une exigence ne menait nulle part.

## Décision

1. **Un seul lien ajouté** (V205) : ISO 9001 §8.5.2 et AS9100 §8.5.2, « Équivalente »,
   indice 100. Une ligne suffit : une équivalence se lit dans les deux sens. Les autres
   clauses communes attendent l'avis de l'expert qualité.
2. **La preuve répond à deux codes** : celui de son exigence et celui de la clause qui la
   contient. Une preuve sur 8.5.1 ne répond donc pas au lien de la 8.5.2. Le sens de lecture
   ne change pas : « Couvre » ne vaut que de la source vers la cible.
3. **Un code visé désigne une clause, à défaut une exigence.** Quand il désigne une exigence,
   son seul texte est soumis à l'IA, et l'acceptation ne pose de preuve que sur elle.
4. **La clause prime** quand un code désigne à la fois une clause et une exigence : le
   comportement antérieur est conservé.
5. **L'origine affichée est le code que le lien nomme** : « ISO 9001 §8.5.2 » pour un lien
   d'exigence, la clause pour un lien de clause.
6. **Les points « suggéré en attente » comptent des exigences**, réunies d'une suggestion à
   l'autre : une clause et l'une de ses exigences, visées ensemble, ne la comptent qu'une fois.

## Conséquences

- Des liens livrés par V53 et restés sans effet s'ouvrent : AS9100 §8.5.1.3 et IATF 16949
  §8.5.1.1 vers ISO 9001 §8.5.1, ISO 13485 §8.2.1 vers ISO 9001 §9.1.2, et ISO 9001 §9.2.1
  vers ISO 14001 et ISO 45001 §9.2.1.
- Une preuve ISO 9001 §9.2.1 peut recevoir deux suggestions par norme, l'une pour la clause
  §9.2, l'autre pour son exigence §9.2.1 : le catalogue porte les deux liens.
- La matrice de co-couverture IMS lit la même table : elle gagne la ligne ISO 9001 §8.5.2,
  et son taux de mutualisation en tient compte.
- Une preuve déjà déposée n'est pas réanalysée d'elle-même.

## Tests d'invariant

`EvidenceSuggestionsOnPostgresTest` déroule, sur le catalogue livré par Flyway, le dépôt, la
suggestion et l'acceptation dans les deux sens, et vérifie qu'une preuve sur 8.5.1 ne propose
rien pour l'AS9100 §8.5.2.
