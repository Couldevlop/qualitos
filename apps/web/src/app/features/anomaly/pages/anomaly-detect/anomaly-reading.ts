import { AnomalyDetectResponse } from '../../anomaly.types';

/**
 * Lecture en clair d'un résultat de détection : combien de relevés sortent du
 * lot, et, pour chacun, les variables qui s'écartent le plus de leur médiane.
 *
 * Tout est calculé sur la matrice envoyée, sans modèle de langue : chaque
 * chiffre cité se retrouve dans les données (§12 — l'IA montre ses sources).
 * La médiane et l'écart absolu médian résistent aux valeurs extrêmes, qui sont
 * justement celles qu'on cherche à décrire.
 */
export interface AnomalyReading {
  summary: string;
  points: string[];
  caution: string;
}

export interface ReadingContext {
  matrix: number[][];
  variableLabel: (index: number) => string;
  /** Période de chaque ligne quand la matrice vient des indicateurs ; vide sinon. */
  periods: string[];
  format: (value: number) => string;
  /** Date de début de période, écrite dans la langue de l'utilisateur. */
  formatPeriod: (period: string) => string;
}

/** Nombre de relevés décrits un par un : au-delà, le tableau prend le relais. */
export const READ_POINTS = 3;
/** Variables citées par relevé : les plus écartées de leur médiane. */
export const READ_VARIABLES = 2;

export function median(values: number[]): number {
  const s = [...values].sort((a, b) => a - b);
  const mid = Math.floor(s.length / 2);
  return s.length % 2 === 0 ? (s[mid - 1] + s[mid]) / 2 : s[mid];
}

/**
 * Écart de chaque variable d'une ligne à sa médiane, rapporté à la dispersion
 * habituelle de la colonne (écart absolu médian). Une colonne sans dispersion
 * est rapportée à sa médiane, pour qu'un écart y reste comparable aux autres.
 */
export function deviations(matrix: number[][], row: number): { feature: number; value: number; median: number; z: number }[] {
  const width = matrix[0]?.length ?? 0;
  const out = [];
  for (let j = 0; j < width; j++) {
    const column = matrix.map(r => r[j]);
    const m = median(column);
    const mad = median(column.map(v => Math.abs(v - m)));
    const scale = mad > 0 ? 1.4826 * mad : Math.max(Math.abs(m), 1);
    const value = matrix[row][j];
    out.push({ feature: j, value, median: m, z: Math.abs(value - m) / scale });
  }
  return out.sort((a, b) => b.z - a.z);
}

export function readAnomalies(res: AnomalyDetectResponse, ctx: ReadingContext): AnomalyReading {
  const n = res.n;
  const features = res.nFeatures;
  const threshold = ctx.format(res.threshold);
  const abnormal = (res.points ?? []).filter(p => p.isAnomaly).sort((a, b) => b.score - a.score);
  const count = abnormal.length;

  const summary = count === 0
    ? $localize`:@@anomaly.read.none:Les ${n}:n: relevés analysés restent homogènes : aucun n'atteint le seuil de ${threshold}:threshold:, quand on regarde ensemble les ${features}:features: variables.`
    : $localize`:@@anomaly.read.some:${count}:count: relevé(s) sur ${n}:n: atteignent le seuil de ${threshold}:threshold: : pris ensemble, leurs ${features}:features: variables ne ressemblent pas à celles des autres relevés.`;

  const points = abnormal.slice(0, READ_POINTS).map(p => {
    const period = ctx.periods[p.index];
    const label = period
      ? $localize`:@@anomaly.read.period:Période du ${ctx.formatPeriod(period)}:period:`
      : $localize`:@@anomaly.read.sample:Échantillon n° ${p.index + 1}:rank:`;
    const score = ctx.format(p.score);
    const ecarts = deviations(ctx.matrix, p.index)
      .filter(d => d.value !== d.median)
      .slice(0, READ_VARIABLES)
      .map(d => $localize`:@@anomaly.read.deviation:${ctx.variableLabel(d.feature)}:name: à ${ctx.format(d.value)}:value: contre ${ctx.format(d.median)}:median: en médiane`)
      .join(' ; ');
    return ecarts
      ? $localize`:@@anomaly.read.point:${label}:label: — score ${score}:score: : ${ecarts}:deviations:.`
      : $localize`:@@anomaly.read.point-combination:${label}:label: — score ${score}:score: : chaque valeur reste dans l'ordinaire, c'est leur combinaison qui est inhabituelle.`;
  });

  const caution = $localize`:@@anomaly.read.caution:Un relevé atypique n'est pas forcément un défaut : vérifiez d'abord la mesure, puis la cause. « Pourquoi ? » détaille la part de chaque variable dans le score.`;
  return { summary, points, caution };
}
