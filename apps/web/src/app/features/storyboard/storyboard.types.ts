/**
 * Types du Storyboard IA (§7.4). Le SPA envoie une liste d'indicateurs (libellé, valeur,
 * tendance/cible optionnelles) + une période à l'engine (`POST /api/v1/ai/storyboard`), qui
 * applique les garde-fous IA (OWASP LLM04) et relaie vers ai-service (LLM réel + fallback).
 * Le tenant vient du JWT côté serveur (jamais envoyé dans le body).
 */

export interface IndicatorPoint {
  label: string;
  value: string;
  /** Tendance optionnelle (ex. « -12 % », « stable », « ↗ »). */
  trend?: string;
  /** Cible optionnelle (ex. « < 2 », « 95 »). */
  target?: string;
  /** Unité optionnelle (ex. « %, j, ppm »). */
  unit?: string;
}

export interface StoryboardRequest {
  /** Mois de la revue, au format « MM/AAAA » (« 05/2026 »). */
  period: string;
  context?: string;
  points: IndicatorPoint[];
}

export interface StoryboardResponse {
  /** Récit narratif généré par l'IA. */
  narrative: string;
  /** Fournisseur LLM ayant produit le récit (explicabilité §12.3). */
  provider: string;
  period: string;
  /** Rappel fidèle des chiffres source (explicabilité §12.3). */
  sources: IndicatorPoint[];
  /** Nombres du récit absents des chiffres source : à vérifier avant usage. */
  unverifiedNumbers?: string[];
  /** ai : premier jet ; ai-corrected : réécrit ; factual : rédigé par le moteur, sans IA. */
  mode?: 'ai' | 'ai-corrected' | 'factual';
}

/** Demande de préremplissage : le mois « MM/AAAA » et les KPI choisis (1 à 50). */
export interface StoryboardPrefillRequest {
  period: string;
  kpiIds: string[];
}

/**
 * Une ligne préremplie depuis un KPI. `value` et `trend` sont absents quand le KPI n'a aucun
 * relevé ce mois-là (`NO_MEASUREMENT`) ; `readings` > 1 : la valeur est la moyenne des relevés
 * du mois.
 */
export interface StoryboardPrefillPoint {
  kpiId: string;
  label: string;
  unit?: string | null;
  target?: string | null;
  value?: string | null;
  trend?: string | null;
  availability: 'MEASURED' | 'NO_MEASUREMENT';
  readings: number;
  frequency?: string | null;
}

export interface StoryboardPrefillResponse {
  period: string;
  points: StoryboardPrefillPoint[];
}
