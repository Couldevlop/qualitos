# ADR 0182 — Importer une norme propre à un client

- **Statut** : Proposé
- **Date** : 2026-12-29
- **Portée** : `api-quality-engine` (module `standards/normimport`, `standards/suggestion`,
  `standards/auditblanc`, `audit`), `web` (Standards Hub)
- **S'appuie sur** : ADR 0046 (référentiels propres au client), ADR 0090 (adoption réservée à
  l'administrateur du client), ADR 0102 (fournisseur d'IA par client), ADR 0181 (exigences
  proches)

## Contexte

Le catalogue du Standards Hub est le même pour tous. Un client ne peut y ajouter qu'un
référentiel né d'une de ses procédures, dont il saisit les exigences une à une. Le fondateur a
demandé qu'un client puisse importer sa ou ses normes, y compris pendant une démonstration, et
qu'elles ne s'appliquent qu'à lui.

## Décision

1. **Un modèle Excel, une ligne par exigence, un classeur par norme.** Aucune IA ne découpe le
   texte : ce qui entre est ce que la personne a écrit.
2. **Un aperçu avant tout enregistrement**, avec les défauts ligne par ligne. L'aperçu ne garde
   rien : à l'import, le classeur est renvoyé et contrôlé de nouveau en entier.
3. **La norme appartient au client.** Elle porte son identifiant, lu dans le jeton, et suit les
   règles des référentiels du client (ADR 0046). Elle est adoptée aussitôt : preuves, score,
   écarts et audit blanc calculé fonctionnent comme pour une norme livrée.
4. **Réservé à l'administrateur du client**, comme l'adoption.
5. **Un code déjà visible du client est refusé**, sans tenir compte de la casse. Deux normes du
   même code rendraient ambiguë la recherche par code, et les équivalences établies pour une
   norme livrée s'appliqueraient à un texte importé.
6. **Le droit d'utiliser le texte est confirmé à l'import**, et l'import est refusé sans cette
   confirmation. Le texte d'une norme est souvent protégé.
7. **L'IA est fermée par défaut.** Le texte ne lui est envoyé que si la personne confirme que son
   droit couvre cet envoi. Les deux confirmations sont inscrites au journal d'audit, sans le
   texte.

## Ce que ferme l'IA fermée

Le serveur l'impose sur les quatre chemins par lesquels le texte d'une norme atteint l'IA :

| Chemin | Effet |
| --- | --- |
| Exigences proches d'une pièce | non proposées, et l'écran le dit |
| Analyse d'une preuve vers une autre norme | non proposée à l'écran ; le texte de la clause n'est jamais transmis |
| Audit blanc IA | refusé (409) ; l'audit blanc calculé reste disponible |
| Rapport d'audit rédigé par l'IA | les questions recopiées de la norme sont omises ; restent la référence de clause, la réponse et les constats |

Sont protégés les intitulés de clauses et le texte des exigences. Le nom de la norme, son code et
les numéros d'exigence peuvent partir : la rédaction de documents s'en sert, et ils ne
reproduisent pas le texte.

## Bornes

Fichier de 5 Mo, 32 Mo une fois décompressé, 2 000 exigences, un million de caractères. L'archive
est contrôlée avant d'être ouverte (`BoundedArchive`, partagé avec la lecture des `.docx`), et un
encodage où les balises ne se comptent pas est refusé. La feuille est lue au fil de l'eau.

L'envoi passe par `/api/v1/document-files`, où le pare-feu applicatif ne lit pas le corps.

## Conséquences

- Changer l'autorisation donnée à l'IA demande un nouvel import.
- Un manager qualité peut modifier les exigences d'une norme importée, comme celles de tout
  référentiel du client.
- Les normes livrées gardent leur comportement : la migration V207 les laisse ouvertes à l'IA.

## Vérification

`NormWorkbookParserTest`, `NormImportServiceTest`, `ExcelNormWorkbookTest`,
`SheetRowsHandlerTest`, `BoundedArchiveTest`, `NormImportControllerTest`, `NormImportFlowTest`,
`NormImportOnPostgresTest`, et un test par chemin vers l'IA dans `RequirementProposalServiceTest`,
`StandardsHubAdapterTest`, `MockAuditServiceTest` et `AuditServiceTest`.
