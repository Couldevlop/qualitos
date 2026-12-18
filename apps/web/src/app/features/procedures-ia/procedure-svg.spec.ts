import { TestBed } from '@angular/core/testing';

import { ProcedureDiagramService } from './procedure-diagram.service';
import { diagramInput } from './procedure-document';
import { esc, flowSvg, loopTarget, orgSvg, svgFor, turtleSvg, wrap } from './procedure-svg';
import { ProcedureSection } from './procedures-ia.types';
import { view } from './testing/procedure-fixture';

const EVIL = '<script>alert("x")</script>&\'';

describe('procedure-svg', () => {

  it('échappe les cinq caractères dangereux', () => {
    expect(esc(EVIL)).toBe('&lt;script&gt;alert(&quot;x&quot;)&lt;/script&gt;&amp;&#39;');
    expect(esc(null)).toBe('');
  });

  it('coupe un texte en lignes bornées et l’abrège au-delà', () => {
    expect(wrap('un deux trois quatre', 9, 5)).toEqual(['un deux', 'trois', 'quatre']);
    const cut = wrap('aaaa bbbb cccc dddd', 4, 2);
    expect(cut.length).toBe(2);
    expect(cut[1].endsWith('…')).toBeTrue();
    expect(wrap('', 10, 2)).toEqual(['']);
  });

  it('renvoie une décision « non » à l’étape précédente quand sa cible est invalide', () => {
    expect(loopTarget(1, 3, 4)).toBe(1);
    expect(loopTarget(0, 3, 4)).toBe(2);
    expect(loopTarget(9, 3, 4)).toBe(2);
    expect(loopTarget(3, 3, 4)).toBe(2);
    expect(loopTarget('x', 1, 4)).toBe(1);
  });

  it('dessine le logigramme en couloirs, avec la boucle « Non »', () => {
    const svg = flowSvg(diagramInput(view()));
    expect(svg.startsWith('<svg')).toBeTrue();
    expect(svg).toContain('Opérateur');
    expect(svg).toContain('<polygon');
    expect(svg).toContain('>Non<');
    expect(svg).toContain('>Oui<');
    expect(svg).toContain('Écart constaté');
    expect(svg).toContain('Résultat conforme');
  });

  it('ne dessine aucun logigramme sans étapes', () => {
    expect(flowSvg({ titre: 't', pilot: 'p', sections: [] })).toBe('');
  });

  it('n’écrit JAMAIS un texte du document sans l’échapper', () => {
    const v = view();
    v.titre = EVIL;
    const etapes = v.sections.find(s => s.type === 'steps') as ProcedureSection;
    etapes.declencheur = EVIL;
    etapes.steps![0].responsable = EVIL;
    etapes.steps![0].activite = EVIL;
    (v.sections.find(s => s.type === 'turtle') as ProcedureSection).entrees = [EVIL];
    v.criteria.pilotFunction.label = EVIL;
    for (const kind of ['flow', 'org', 'turtle'] as const) {
      const svg = svgFor(kind, diagramInput(v));
      expect(svg).withContext(kind).not.toContain('<script');
      expect(svg).withContext(kind).not.toContain('"x"');
    }
  });

  it('place le pilote en tête de l’organigramme et les autres fonctions dessous', () => {
    const svg = orgSvg(diagramInput(view()));
    expect(svg).toContain('Pilote du processus');
    expect(svg).toContain('Opérateur');
    expect(orgSvg({ titre: 't', pilot: 'P', sections: [] })).toContain('Pilote du processus');
  });

  it('remplit la tortue, indicateurs compris', () => {
    const svg = turtleSvg(diagramInput(view()));
    expect(svg).toContain('Taux de NC');
    expect(svg).toContain('PROCESSUS');
    expect(turtleSvg({ titre: 't', pilot: 'p', sections: [] })).toBe('');
  });

  it('rend un schéma insérable, à la largeur de son cadre', () => {
    const d = TestBed.inject(ProcedureDiagramService);
    expect(d.svg('org', view())).toContain('<svg');
    expect(d.safe('org', view())).toBeTruthy();
  });
});
