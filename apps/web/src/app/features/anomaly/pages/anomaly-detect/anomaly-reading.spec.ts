import { AnomalyDetectResponse } from '../../anomaly.types';
import { deviations, median, readAnomalies, READ_POINTS, ReadingContext } from './anomaly-reading';

/** Deux indicateurs sur six périodes ; la quatrième décroche sur les deux. */
const MATRIX = [
  [96, 1.0],
  [97, 1.1],
  [95, 0.9],
  [82, 4.2],
  [96, 1.0],
  [97, 1.2]
];
const PERIODS = ['2026-01-01', '2026-02-01', '2026-03-01', '2026-04-01', '2026-05-01', '2026-06-01'];

function response(points: { index: number; score: number; isAnomaly: boolean }[], threshold = 0.6): AnomalyDetectResponse {
  return {
    n: MATRIX.length, nFeatures: 2, method: 'isolation_forest', contamination: 0.1, threshold,
    anomalyCount: points.filter(p => p.isAnomaly).length,
    hasAnomalies: points.some(p => p.isAnomaly),
    points: points.map(p => ({ ...p, topFeature: null })),
    capaId: null
  };
}

function ctx(over: Partial<ReadingContext> = {}): ReadingContext {
  return {
    matrix: MATRIX,
    variableLabel: i => ['FPY', 'REBUT'][i],
    periods: PERIODS,
    format: v => String(Math.round(v * 1000) / 1000),
    formatPeriod: p => p.slice(0, 10).split('-').reverse().join('/'),
    ...over
  };
}

describe('anomaly-reading', () => {
  it('médiane paire et impaire', () => {
    expect(median([3, 1, 2])).toBe(2);
    expect(median([4, 1, 3, 2])).toBe(2.5);
  });

  it('classe les variables du relevé par écart à leur médiane', () => {
    const d = deviations(MATRIX, 3);
    expect(d.map(x => x.feature)).toEqual([1, 0]);
    expect(d[0].value).toBe(4.2);
    expect(d[0].median).toBe(1.05);
    expect(d[1].median).toBe(96);
  });

  it('rapporte à la médiane une colonne sans dispersion', () => {
    const flat = [[5, 1], [5, 2], [5, 3], [7, 2]];
    const d = deviations(flat, 3);
    const col0 = d.find(x => x.feature === 0)!;
    expect(col0.z).toBeCloseTo(2 / 5, 6);
  });

  it('nomme la période, le score et les deux variables qui décrochent', () => {
    const r = readAnomalies(response([
      { index: 3, score: 0.74, isAnomaly: true },
      { index: 0, score: 0.41, isAnomaly: false }
    ]), ctx());
    expect(r.summary).toBe('1 relevé(s) sur 6 atteignent le seuil de 0.6 : pris ensemble, leurs 2 variables ne ressemblent pas à celles des autres relevés.');
    expect(r.points).toEqual([
      'Période du 01/04/2026 — score 0.74 : REBUT à 4.2 contre 1.05 en médiane ; FPY à 82 contre 96 en médiane.'
    ]);
    expect(r.caution).toContain('pas forcément un défaut');
  });

  it('dit que tout est homogène quand rien n’atteint le seuil', () => {
    const r = readAnomalies(response([{ index: 0, score: 0.3, isAnomaly: false }]), ctx());
    expect(r.summary).toBe('Les 6 relevés analysés restent homogènes : aucun n\'atteint le seuil de 0.6, quand on regarde ensemble les 2 variables.');
    expect(r.points).toEqual([]);
  });

  it('numérote l’échantillon quand la matrice a été saisie à la main', () => {
    const r = readAnomalies(response([{ index: 3, score: 0.74, isAnomaly: true }]), ctx({ periods: [] }));
    expect(r.points[0].startsWith('Échantillon n° 4 — score 0.74')).toBeTrue();
  });

  it('signale une combinaison inhabituelle quand chaque valeur est à sa médiane', () => {
    const m = [[1, 1], [1, 1], [1, 1]];
    const res = { ...response([{ index: 1, score: 0.9, isAnomaly: true }]), n: 3 };
    const r = readAnomalies(res, ctx({ matrix: m, periods: [] }));
    expect(r.points[0]).toContain('c\'est leur combinaison qui est inhabituelle');
  });

  it('décrit au plus trois relevés, du plus atypique au moins atypique', () => {
    const pts = [0, 1, 2, 3, 4].map(i => ({ index: i, score: 0.6 + i / 100, isAnomaly: true }));
    const r = readAnomalies(response(pts), ctx());
    expect(r.points.length).toBe(READ_POINTS);
    expect(r.points[0]).toContain('2026-05-01');
  });
});
