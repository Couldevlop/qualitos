# Storyboard IA

[← Retour à l'espace technique](README.md)

L'écran `/storyboard` fait rédiger par l'IA un court récit autour d'indicateurs, pour une
revue de direction (§7.4). Deux routes du moteur de qualité le servent ; seule la seconde
appelle le modèle.

## 1. Contrat REST

| Route | Rôle | Appel au modèle |
| --- | --- | --- |
| `POST /api/v1/ai/storyboard/prefill` | Lignes préremplies depuis les KPI choisis, pour un mois | Non |
| `POST /api/v1/ai/storyboard` | Rédaction du récit à partir des lignes | Oui, une ou deux fois |

Les deux routes exigent un des rôles `QUALITY_MANAGER`, `DIRECTOR_QUALITY`, `AUDITOR`,
`ADMIN_TENANT`, `SUPER_ADMIN` ou `ADMIN`. La lecture des KPI (`GET /api/v1/kpis`) est
ouverte à tout authentifié : le préremplissage ne donne rien de plus que ce que ces rôles
lisent déjà. Le client vient du jeton, jamais du corps.

**Période.** Les deux routes reçoivent le mois au format `MM/AAAA` (`05/2026`). Un autre
texte est refusé en 400 (`StoryboardMonth.FORMAT`). Le libellé transmis au modèle est ce
même `05/2026`.

**Préremplissage.** Corps `{ "period": "05/2026", "kpiIds": [ … ] }`, de 1 à 50
identifiants, doublons retirés, ordre conservé. Réponse : une ligne par KPI avec `label`
(nom du KPI, coupé à 200 caractères), `unit`, `target`, `value`, `trend`,
`availability`, `readings`, `frequency`. Refus : KPI inconnu ou d'un autre client, 404 ;
KPI non actif, 409.

**Rédaction.** Erreurs rendues à l'écran : 400 (validation), 413 et 429 (garde-fous IA),
422 (la passerelle IA refuse la demande, `AiRequestRejectedException`), 502 (passerelle
injoignable), 503 (disjoncteur), 504 (délai du proxy dépassé).

## 2. Règles du préremplissage

Elles sont dans `storyboard.domain.IndicatorDraft` et se testent sans Spring.

- **Mois.** Du 1er à minuit UTC au 1er du mois suivant, exclu. C'est le découpage des
  relevés partout ailleurs : un relevé est daté au jour saisi, à minuit UTC, et la revue
  d'objectifs range les relevés par mois UTC (`ObjectivePeriodSeries`).
- **Valeur.** Les relevés dont la période **commence** dans le mois. Un seul relevé : sa
  valeur. Plusieurs (KPI quotidien, hebdomadaire, temps réel) : leur **moyenne**, avec
  `readings` > 1. C'est l'agrégat de la revue d'objectifs : sommer fausserait un taux,
  garder le dernier jetterait les autres. La moyenne garde au moins deux décimales, ou la
  précision des relevés si elle est plus fine.
- **Aucun relevé ce mois-là.** `availability` vaut `NO_MEASUREMENT`, `value` et `trend`
  restent vides. Rien n'est inventé. C'est le cas d'un KPI trimestriel ou annuel hors du
  mois où sa période commence. L'écran le signale, et la génération reste bloquée tant
  que la ligne n'a pas de valeur.
- **Tendance.** L'écart avec le dernier mois mesuré avant celui-ci, calculé de la même
  façon. Ce n'est pas forcément le mois précédent : un mois sans relevé ne compte pas pour
  zéro. Formes : `+1,2 pt` pour une unité `%`, `-3 j`, `stable` pour un écart nul. Un
  premier relevé n'a pas de tendance.
- **Cible.** `≥ x` pour un KPI `HIGHER_IS_BETTER`, `≤ x` pour `LOWER_IS_BETTER`. Sans
  cible ou sans sens, pas de cible.

Ces formes sont celles que le contrôle du récit sait lire (`StoryboardService.targetMet`
et `direction`) : un point prérempli ne déclenche pas de réécriture à tort.

Les relevés se lisent par `KpiMeasurementRepository.findStartingBetween` et
`findFirstByTenantIdAndKpiIdAndPeriodStartLessThanOrderByPeriodStartDesc`. Le client
est dans la requête. L'index `idx_kpi_measure_tenant_kpi_period` (V25) les sert.

## 3. Délais de la rédaction

Lucie-7B sur processeur répond en 30 à 58 s par appel en préproduction. Le moteur fait un
second appel au plus, quand le premier récit contient des erreurs (chiffre absent, « de X
à Y » inventé, sens contraire à la tendance). Après deux récits faux, le moteur rédige
lui-même le récit factuel.

| Maillon | Délai |
| --- | --- |
| Ingress `qualitos-ai-sync` (`/api/v1/ai/storyboard`) | 300 s en lecture et en envoi |
| Budget de la rédaction (`qualitos.ai.storyboard-budget-ms`) | 270 s par défaut |
| Moteur vers ai-service (`AI_READ_TIMEOUT_MS`) | Inchangé, partagé par toutes les fonctions d'IA |

Le second appel n'est tenté que si deux fois la durée du premier tient dans le budget.
Sinon, le récit factuel est rendu tout de suite. Le budget ne borne pas un appel isolé :
un premier appel de plus de 300 s reste coupé par le proxy (504, « Génération trop
longue » à l'écran). L'ingress principal garde le délai de 60 s pour le reste de l'API.
