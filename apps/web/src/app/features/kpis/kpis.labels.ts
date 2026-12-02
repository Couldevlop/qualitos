import { KpiFrequency } from './kpis.types';

/**
 * Les cadences de relevé, écrites dans la langue de l'écran.
 *
 * <p>Elles s'affichaient en code brut — « MONTHLY » — là où la fréquence se
 * lisait. Le code n'est ni traduit, ni lisible par qui n'écrit pas de SQL.
 *
 * <p>Le repli porte sur le code lui-même, et non sur un tiret : une valeur
 * venue d'un catalogue client (ADR 0111) qu'on n'a pas traduite vaut mieux
 * qu'un champ qui paraît vide.
 */
const FREQUENCES: Readonly<Record<KpiFrequency, string>> = {
  REALTIME:  $localize`:@@kpis.frequency.realtime:Temps réel`,
  DAILY:     $localize`:@@kpis.frequency.daily:Quotidienne`,
  WEEKLY:    $localize`:@@kpis.frequency.weekly:Hebdomadaire`,
  MONTHLY:   $localize`:@@kpis.frequency.monthly:Mensuelle`,
  QUARTERLY: $localize`:@@kpis.frequency.quarterly:Trimestrielle`,
  YEARLY:    $localize`:@@kpis.frequency.yearly:Annuelle`,
  ON_DEMAND: $localize`:@@kpis.frequency.on-demand:À la demande`
};

export function kpiFrequencyLabel(frequency: KpiFrequency | null | undefined): string {
  return frequency ? FREQUENCES[frequency] ?? frequency : '';
}
