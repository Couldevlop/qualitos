import { MeasureResult } from './pdca.types';

const MEASURE_RE = /^[-+]?\d{1,14}(?:[.,]\d{1,4})?$/;

/**
 * Lit une mesure saisie, virgule ou point décimal. `null` : rien de saisi ;
 * `undefined` : ce n'est pas un nombre que le moteur garderait tel quel.
 */
export function parseMeasure(text: string): number | null | undefined {
  const compact = text.replace(/\s/g, '');
  if (!compact) { return null; }
  return MEASURE_RE.test(compact) ? Number(compact.replace(',', '.')) : undefined;
}

/** Une mesure telle qu'on la relit dans son champ, avec le séparateur de la langue. */
export function formatMeasure(value: number | null | undefined, locale: string): string {
  if (value === null || value === undefined) { return ''; }
  const comma = (1.5).toLocaleString(locale).includes(',');
  return comma ? String(value).replace('.', ',') : String(value);
}

/**
 * Le même verdict que le moteur, rendu pendant la saisie : le sens se lit du
 * départ vers la cible, qu'il faille monter ou descendre.
 */
export function measureResult(
  baseline: number | null | undefined,
  target: number | null | undefined,
  measured: number | null | undefined
): MeasureResult {
  if (baseline == null || target == null || measured == null) { return 'PENDING'; }
  const reached = target === baseline ? measured === target
    : target > baseline ? measured >= target
    : measured <= target;
  return reached ? 'REACHED' : 'NOT_REACHED';
}
