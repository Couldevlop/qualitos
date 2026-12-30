# ADR 0183 — Choisir les normes qui partagent une clause au moment de lier une preuve

- **Statut** : Proposé
- **Date** : 2026-12-30
- **Portée** : `ai-service` (`match-requirement`), `api-quality-engine` (module
  `standards/suggestion`, migration V208), `web` (onglet *Mes preuves*)
- **S'appuie sur** : ADR 0165 (suggestions entre normes), ADR 0181 (exigences proches),
  ADR 0182 (normes importées, texte fermé à l'IA)

## Contexte

Une même pièce prouve souvent la même clause dans plusieurs normes. L'écran n'en parlait
qu'après le rattachement, et seulement pour les correspondances du catalogue
(`norm_clause_mapping`). Ce catalogue ne portait aucune clause du chapitre 7 : un dossier de
compétences (7.2) lié à l'ISO 9001 ne menait à aucune autre norme.

## Mesures

Faites le 30 décembre 2026 avec `bge-m3`, sur les 42 exigences de l'ISO 9001 rapprochées de
celles de neuf normes du catalogue. **La justesse a été jugée par l'équipe de développement,
pas par un expert qualité.**

Une exigence « la plus proche » existe toujours, même dans une norme sans rapport, et aucun
seuil de score ne sépare le bon du mauvais (0,75 pour un rapprochement juste, 0,81 pour un
faux). On garde donc une paire seulement si elle est **réciproque** : chacune des deux
exigences est la plus proche de l'autre dans sa propre norme.

| Vers | Paires réciproques | Jugées justes |
| --- | --- | --- |
| ISO 14001, 45001, 22301 et 27001 | 71 | 66 |
| Normes sectorielles (AS9100, IATF 16949, ISO 13485…) | 45 | non comptées ; plusieurs sont fausses |

La clause 7.2 est retrouvée dans les quatre normes de la première ligne.

## Décision

1. Quand une exigence et un document sont choisis, l'écran montre **« Normes qui partagent
   cette clause »** : d'abord les équivalences du catalogue, puis, pour les autres normes
   adoptées, les rapprochements réciproques. Chaque ligne dit son origine : « Équivalence du
   catalogue » ou « Proche selon l'IA, à vérifier ».
2. **Rien n'est coché d'avance**, et le score n'est pas affiché. Au clic sur *Lier*, la pièce
   est liée à l'exigence choisie, puis aux normes cochées en une transaction : toutes ou
   aucune. Une exigence déjà prouvée par ce fichier est sautée.
3. **Aucun modèle de langage** : seuls les textes des exigences sont comparés, jamais le
   document. Une norme fermée à l'IA (ADR 0182) n'est pas envoyée, qu'elle soit celle de départ
   ou une norme à comparer.
4. L'écran compare **cinq normes par appel**, l'un après l'autre : l'encodage d'une norme encore
   inconnue du cache prend environ 0,2 s par exigence, et le proxy coupe à 60 s.
5. La migration V208 ajoute les clauses communes absentes du catalogue, d'après leur intitulé
   et non leur numéro. Elle corrige aussi un lien de V53 : la non-conformité de l'ISO
   9001 (10.2) mène à la 10.1 de l'ISO 22301, et non à sa 10.2, qui est l'amélioration continue.
6. L'analyse qui suit le rattachement ne repropose plus une clause déjà prouvée par la pièce.

## Conséquences

- V208 sert aussi la co-couverture IMS et les suggestions entre normes, qui lisent la même table.
- Vers une norme sectorielle, le rapprochement se trompe plus souvent : d'où la mention.
- Si la pose sur les autres normes échoue, la première preuve reste acquise et l'écran le dit.

## Vérification

`SharedClauseServiceTest`, `SharedClauseControllerTest`, `StandardsHubAdapterTest`,
`test_match_requirement.py`, `shared-standards.component.spec.ts`.
