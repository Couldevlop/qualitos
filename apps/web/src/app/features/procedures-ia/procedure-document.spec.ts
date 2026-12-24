import {
  blocksToHtml,
  buildBlocks,
  critClass,
  diagramKindOf,
  revisionRows,
  svgToPng,
  sigRows,
  statusBadgeClass,
  statusLabel,
  storedColumn,
  toText,
  viewOf
} from './procedure-document';
import { ProcedureSection } from './procedures-ia.types';
import { signatory, view } from './testing/procedure-fixture';

describe('procedure-document', () => {

  it('libelle chaque statut comme la maquette', () => {
    expect(statusLabel('BROUILLON')).toBe('Brouillon');
    expect(statusLabel('MODIF')).toBe('Modification demandée');
    expect(statusLabel('VALIDE')).toBe('Validé · prêt pour signature');
    expect(statusLabel('SIGNATURE')).toBe('En signature');
    expect(statusLabel('APPROUVE')).toBe('Approuvé');
    expect(statusBadgeClass('BROUILLON')).toBe('');
    expect(statusBadgeClass('APPROUVE')).toBe('v');
    expect(statusBadgeClass('VALIDE')).toBe('b');
  });

  it('insère la criticité gravité × probabilité sans la stocker', () => {
    const s = view().sections.find(x => x.id === 'risques') as ProcedureSection;
    const v = viewOf(s);
    expect(v.ci).toBe(3);
    expect(v.cols[3]).toBe('Criticité');
    expect(v.rows[0][3]).toBe('15');
    expect(s.rows![0].length).toBe(4);
    expect(storedColumn(4, v.ci)).toBe(3);
    expect(storedColumn(1, v.ci)).toBe(1);
    expect(storedColumn(2, -1)).toBe(2);
  });

  it('calcule la criticité sur les en-têtes de chaque langue de rédaction', () => {
    [['Severity (1-5)', 'Probability (1-5)'], ['Gravedad (1-5)', 'Probabilidad (1-5)'],
      ['Schweregrad (1-5)', 'Wahrscheinlichkeit (1-5)']].forEach(cols => {
      expect(viewOf({ id: 'r', titre: 'r', type: 'table', cols, rows: [['4', '3']] }).rows[0]).toEqual(['4', '3', '12']);
    });
  });

  it('ne calcule rien sur un tableau sans gravité ni probabilité', () => {
    const s: ProcedureSection = { id: 'x', titre: 'x', type: 'table', cols: ['A'], rows: [['1']] };
    expect(viewOf(s).ci).toBe(-1);
    expect(viewOf({ id: 'y', titre: 'y', type: 'table' }).cols).toEqual([]);
  });

  it('classe la criticité en trois paliers', () => {
    expect(critClass('4')).toBe('c1');
    expect(critClass('8')).toBe('c2');
    expect(critClass('15')).toBe('c3');
  });

  it('dit pour chaque signataire sa fonction, son état et son empreinte', () => {
    const v = view({
      signatories: [
        signatory({ status: 'SIGNED', signedAt: '2026-12-18T10:00:00Z', hash: '0123456789abcdef' }),
        signatory({ id: 's2', pilot: false, required: true, status: 'REQUESTED', displayName: null }),
        signatory({ id: 's3', pilot: false, required: false })
      ]
    });
    const rows = sigRows(v, () => 'DATE');
    expect(rows[0]).toEqual(['Pilote · Responsable qualité', 'Paule Pilote', 'Signé', 'DATE · 0123456789ab']);
    expect(rows[1]).toEqual(['Responsable qualité (obligatoire)', '—', 'En attente', '—']);
    expect(rows[2][0]).toBe('Responsable qualité (optionnel)');
    expect(rows[2][2]).toBe('Non demandé');
    expect(revisionRows(v, d => 'J' + d)[0][1]).toBe('J2026-12-18');
  });

  it('associe un schéma aux seules sections qui en portent', () => {
    expect(diagramKindOf({ id: 'a', titre: 'a', type: 'steps' })).toBe('flow');
    expect(diagramKindOf({ id: 'a', titre: 'a', type: 'org' })).toBe('org');
    expect(diagramKindOf({ id: 'a', titre: 'a', type: 'turtle' })).toBe('turtle');
    expect(diagramKindOf({ id: 'a', titre: 'a', type: 'text' })).toBeNull();
  });

  it('rend le texte brut du document', () => {
    const t = toText(view());
    expect(t.startsWith('Acme — Procédure : Maîtrise des non-conformités (PR-QUA-001, V0.1)')).toBeTrue();
    expect(t).toContain('1. OBJET');
    expect(t).toContain('- ISO 9001');
    expect(t).toContain('Écart non détecté | 5 | 3');
    expect(t).toContain('1. Déclarer (Opérateur) : On déclare.');
  });

  it('assemble les blocs dans l’ordre de la maquette et échappe le HTML pour Word', async () => {
    const v = view();
    v.titre = '<b>T</b>';
    const raster = jasmine.createSpy('raster').and.resolveTo({ url: 'data:image/png;base64,AA', w: 10, h: 5 });
    const blocks = await buildBlocks(v, raster, () => 'D', () => 'J');
    expect(blocks[0]).toEqual({ t: 'title', x: 'Procédure : <b>T</b>' });
    expect(raster).toHaveBeenCalledTimes(3);
    expect(blocks[blocks.length - 1]).toEqual(jasmine.objectContaining({ t: 'p', small: true }));
    const html = blocksToHtml(blocks);
    expect(html).toContain('&lt;b&gt;T&lt;/b&gt;');
    expect(html).not.toContain('<b>T</b>');
    expect(html).toContain('<img src="data:image/png;base64,AA" width="10">');
    expect(html).toContain('<ul><li>ISO 9001</li></ul>');
    expect(html).toContain('<h3 style="color:#0E2A4D">6.1 Déclarer — Opérateur</h3>');
  });

  it('rastérise un schéma en PNG au double de sa taille', async () => {
    const png = await svgToPng('<svg xmlns="http://www.w3.org/2000/svg" width="20" height="10"><rect width="20" height="10"/></svg>');
    expect(png.w).toBe(20);
    expect(png.h).toBe(10);
    expect(png.url.startsWith('data:image/png')).toBeTrue();
  });

  it('refuse un schéma sans dimensions ou illisible', async () => {
    await expectAsync(svgToPng('<svg></svg>')).toBeRejected();
    await expectAsync(svgToPng('<svg width="5" height="5"><unclosed')).toBeRejectedWithError('Rendu d’un schéma impossible.');
  });
});
