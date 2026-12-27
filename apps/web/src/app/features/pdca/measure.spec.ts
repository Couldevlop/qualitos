import { formatMeasure, measureResult, parseMeasure } from './measure';

describe('mesures d\'une étape CHECK', () => {

  it('accepte la virgule et le point décimaux', () => {
    expect(parseMeasure('1,4')).toBe(1.4);
    expect(parseMeasure(' 1.4 ')).toBe(1.4);
    expect(parseMeasure('-3')).toBe(-3);
    expect(parseMeasure('12 500')).toBe(12500);
  });

  it('distingue un champ vide d\'une saisie illisible', () => {
    expect(parseMeasure('  ')).toBeNull();
    for (const text of ['abc', '1,4 %', '1,2,3', '1.00001', '123456789012345']) {
      expect(parseMeasure(text)).withContext(text).toBeUndefined();
    }
  });

  it('juge la cible dans le sens du départ', () => {
    expect(measureResult(1.4, 1.0, 1.0)).toBe('REACHED');
    expect(measureResult(1.4, 1.0, 1.1)).toBe('NOT_REACHED');
    expect(measureResult(80, 90, 90)).toBe('REACHED');
    expect(measureResult(80, 90, 89)).toBe('NOT_REACHED');
    expect(measureResult(5, 5, 5)).toBe('REACHED');
    expect(measureResult(5, 5, 4)).toBe('NOT_REACHED');
    expect(measureResult(5, 5, 6)).toBe('NOT_REACHED');
  });

  it('attend tant qu\'une des trois valeurs manque', () => {
    expect(measureResult(null, 1, 1)).toBe('PENDING');
    expect(measureResult(1, undefined, 1)).toBe('PENDING');
    expect(measureResult(1, 1, null)).toBe('PENDING');
  });

  it('relit une mesure avec le séparateur de la langue', () => {
    expect(formatMeasure(1.4, 'fr')).toBe('1,4');
    expect(formatMeasure(1.4, 'en')).toBe('1.4');
    expect(formatMeasure(0, 'fr')).toBe('0');
    expect(formatMeasure(null, 'fr')).toBe('');
    expect(formatMeasure(undefined, 'fr')).toBe('');
  });
});
