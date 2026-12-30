# ADR 0181 — Les exigences les plus proches proposées au dépôt d'une preuve

- **Statut** : Proposé
- **Date** : 2026-12-29
- **Portée** : `ai-service` (`rank_requirements`), `api-quality-engine` (module
  `standards/suggestion`), `web` (onglet *Mes preuves*)
- **S'appuie sur** : ADR 0049 (embeddings servis par Ollama), ADR 0165 (suggestions entre
  normes), ADR 0171 (preuves déposées depuis l'espace d'une norme)

## Contexte

Pour lier une preuve, il fallait trouver soi-même l'exigence parmi toutes celles de la norme
(42 pour l'ISO 9001). L'analyse par l'IA n'aide pas à ce moment : elle part après le
rattachement, et ne cherche que dans les **autres** normes adoptées.

## Mesures

Faites le 28 et le 29 décembre 2026 sur les 42 exigences de l'ISO 9001, avec quatre
procédures et un document sans rapport avec la norme. **Les exigences attendues ont été fixées
par l'équipe de développement, pas par un expert qualité, et l'échantillon est petit.**

| Méthode | Une exigence attendue parmi les trois premières |
| --- | --- |
| Modèle de langage local (Ministral 3B) sur toute la norme | 2 sur 4, en 55 à 137 s |
| Embeddings `bge-m3` sur le texte entier | 1 sur 4 |
| Embeddings sur le titre et les 500 premiers caractères | **4 sur 4** |
| Même méthode, titre remplacé par un nom de fichier sans signification | 3 sur 4 |
| Même méthode, sans aucun titre | 2 sur 4 |

Le document sans rapport reçoit lui aussi trois exigences, avec des scores (0,58 à 0,59)
voisins de ceux de bonnes réponses (0,61 à 0,67) : aucun seuil ne les sépare.

Durée avec le code livré : 12,7 s au premier appel, environ 2 s ensuite.

## Décision

1. Dès qu'une pièce est choisie et qu'aucune exigence ne l'est, l'écran montre les **trois
   exigences les plus proches** : proximité entre le titre (sans ses parenthèses) suivi des 500
   premiers caractères, et chaque exigence précédée du titre de sa clause.
2. **Une ressemblance, pas un verdict.** L'écran le dit, montre le titre lu, ne présélectionne
   rien et n'affiche pas le score, qui serait pris pour une confiance. La liste complète reste
   ouverte.
3. **Rien n'est enregistré.** Un fichier à téléverser est lu en mémoire puis oublié : une
   proposition abandonnée ne laisse pas de document dans la GED. Le rattachement passe
   ensuite par le chemin ordinaire.
4. **Aucun modèle de langage.** Les embeddings sont calculés localement, après masquage des
   données personnelles, par la passerelle et sous son garde-fou de débit. Une panne se dit ;
   elle ne donne jamais un classement de repli.
5. Les vecteurs des exigences sont gardés en mémoire par l'`ai-service`, sous l'empreinte du
   texte, dans un cache borné.

6. **La clause citée passe d'abord** (ajout du 30 décembre 2026). Le titre et le même extrait
   sont lus à la recherche de numéros de clause. Dans le titre, un numéro suffit ; dans le
   texte, il doit être annoncé (« clause », « § », « article », « exigence »), car un document a
   sa propre numérotation. Les exigences de la norme ouverte qui portent ce numéro, ou qu'il
   contient, viennent en tête, sous la mention « Clause citée dans le document » ; la
   ressemblance complète la liste jusqu'à trois. Mesuré en préprod : pour un dossier de
   compétences citant « clause 7.2 » dès ses premières lignes, la ressemblance seule plaçait
   7.2 troisième, puis l'omettait une fois le numéro retiré du nom du fichier.
7. **Un même fichier ne se lie qu'une fois à une exigence** (même date). Chaque dépôt crée un
   document, donc comparer les documents ne suffisait pas : on compare le fichier de leur
   dernière version (ADR 0094). Le doublon est refusé (409) et rien n'est déposé. L'acceptation
   d'une suggestion saute l'exigence déjà couverte par ce fichier au lieu d'échouer.

## Conséquences

- La norme citée n'est pas vérifiée : un document qui cite « ISO 14001 § 7.2 » met aussi 7.2 en
  tête dans l'ISO 9001. La mention dit ce qui est cité, la personne choisit.

- La qualité de la proposition dépend du titre du document. Un nom de fichier comme
  `scan_0042.pdf` la dégrade.
- Un fichier téléversé est transmis deux fois : pour la proposition, puis pour le dépôt.
- L'avis d'un modèle de langage sur ces trois exigences est un lot distinct.

## Vérification

`RequirementProposalServiceTest`, `DocumentOpeningTest`, `CitedClausesTest`, `SameFileEvidenceFlowTest`, `RequirementProposalControllerTest`,
`test_rank_requirements.py`, `test_rank_requirements_router.py`,
`requirement-proposals.component.spec.ts`.
