# ADR 0174 — Langue de rédaction des procédures

- **Statut** : Proposé
- **Date** : 2026-12-24
- **Portée** : `api-quality-engine`, module `procedure` (critères, invites, titres des
  sections, exports) ; `apps/web`, fenêtre « Nouveau processus ».
- **S'appuie sur** : ADR 0166 (rédaction de procédures assistée par l'IA), ADR 0173
  (contrôles du brouillon)

## Contexte

Décision des fondateurs : « Nouveau processus » propose le choix de la langue, comme la
génération documentaire du Standards Hub. Jusqu'ici, l'invite, les titres des sections et
les exports étaient en français seulement.

## Décision

1. **Mêmes langues** que la génération documentaire : français (défaut), anglais,
   espagnol, allemand. La langue est un critère de la procédure (`language` : `fr`, `en`,
   `es`, `de`) ; un code inconnu est refusé (400).
2. **Sans migration** : les critères sont en JSONB. Une procédure enregistrée sans langue
   est en français.
3. **L'IA** reçoit la langue à la rédaction, à la réécriture et à l'ajout d'une section.
   La consigne garde les clés du JSON et les valeurs `action` et `decision`, que le moteur
   relit. L'invite française n'a pas changé.
4. **Les textes fixes du document** (titres des sections, colonnes, statut, fonctions,
   diagrammes, en-têtes et pieds des exports PDF et Word) suivent la langue choisie. Ils
   sont dans une seule énumération du domaine, `ProcedureLabel`.
5. **Les contrôles de l'ADR 0173** lisent les renvois d'étape dans les quatre langues
   (« étape 2 », « step 2 », « paso 2 », « etapa 2 », « Schritt 2 »).

## Limites

- Le **modèle local** n'existe qu'en français. La procédure qu'il crée est enregistrée en
  français, quelle que soit la langue demandée ; la fenêtre le dit avant de le proposer.
- Les **notes de contrôle automatique**, adressées au relecteur, restent en français.
- Les libellés de l'écran et la copie pour Word suivent la langue de l'interface, pas
  celle du document.
- La langue ne change plus après la génération.
- La qualité de rédaction du modèle dans chaque langue n'a pas été mesurée.
