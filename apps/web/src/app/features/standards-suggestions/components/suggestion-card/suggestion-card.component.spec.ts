import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { provideRouter } from '@angular/router';

import { StandardsSuggestionsSharedModule } from '../../standards-suggestions-shared.module';
import { EvidenceSuggestion } from '../../standards-suggestions.types';
import { SuggestionCardComponent } from './suggestion-card.component';

function suggestion(over: Partial<EvidenceSuggestion> = {}): EvidenceSuggestion {
  return {
    id: 's1', status: 'PENDING', sourceEvidenceId: 'ev1', documentId: 'doc1',
    documentTitle: 'Politique qualité v3.2', documentVersionId: 'v3', documentVersionNumber: 3,
    documentVersionStatus: 'PUBLISHED', documentSigned: false,
    sourceStandardCode: 'iso-9001', sourceClauseCode: '5.2',
    targetStandardCode: 'iso-14001', targetClauseCode: '5.2', linkType: 'COVERS', linkConfidence: 80,
    verdict: 'FITS', confidence: 81, justification: 'Couvre la politique.',
    passage: 'Nous protégeons l\'environnement', passagePage: null,
    missing: [], textTruncated: true,
    createdAt: '2026-12-18T09:00:00Z', decidedAt: null, refusalReason: null,
    ...over
  };
}

describe('SuggestionCardComponent', () => {
  let fixture: ComponentFixture<SuggestionCardComponent>;
  let component: SuggestionCardComponent;
  let el: HTMLElement;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [StandardsSuggestionsSharedModule, NoopAnimationsModule],
      providers: [provideRouter([])]
    }).compileComponents();
    fixture = TestBed.createComponent(SuggestionCardComponent);
    component = fixture.componentInstance;
    el = fixture.nativeElement as HTMLElement;
  });

  function show(s: EvidenceSuggestion | null, canDecide = true): void {
    fixture.componentRef.setInput('suggestion', s);
    fixture.componentRef.setInput('canDecide', canDecide);
    fixture.detectChanges();
  }

  it('montre la clause visée, le lien, la confiance, le verdict, le passage et la lecture tronquée', () => {
    show(suggestion());
    const text = el.textContent ?? '';
    expect(text).toContain('ISO 9001 §5.2');
    expect(text).toContain('ISO 14001 §5.2');
    expect(text).toContain('Lien catalogue : Couvre');
    expect(text).toContain('Indice du catalogue 80 %');
    expect(text).toContain('Confiance de l\'IA 81 %');
    expect(text).toContain('Version publiée');
    expect(text).toContain('Verdict : Convient');
    expect(text).toContain('Couvre la politique.');
    expect(text).toContain('Nous protégeons l\'environnement');
    expect(text).toContain('seule sa première partie a été lue');
    expect(text).not.toContain('Ce qui manque');
    expect(text).not.toContain('page ');
  });

  it('n\'invente pas d\'indice pour une suggestion antérieure', () => {
    show(suggestion({ linkConfidence: null }));
    expect(el.querySelector('[data-test="indice-catalogue"]')).toBeNull();
    expect(el.textContent).toContain('Lien catalogue : Couvre');
  });

  it('dit ce qui manque à une suggestion partielle', () => {
    show(suggestion({ verdict: 'PARTIAL', missing: ['Prévention des pollutions'] }));
    expect(el.textContent).toContain('Ce qui manque');
    expect(el.textContent).toContain('Prévention des pollutions');
  });

  it('rend la décision choisie sans appeler le serveur elle-même', () => {
    show(suggestion());
    const accepted: EvidenceSuggestion[] = [];
    const partial: EvidenceSuggestion[] = [];
    const refused: string[] = [];
    component.accepted.subscribe(s => accepted.push(s));
    component.acceptedAsPartial.subscribe(s => partial.push(s));
    component.refused.subscribe(r => refused.push(r));

    const buttons = Array.from(el.querySelectorAll<HTMLButtonElement>('.actions button'));
    buttons.find(b => b.textContent?.trim() === 'Accepter')!.click();
    buttons.find(b => b.textContent?.trim() === 'Accepter comme partielle')!.click();
    component.refuse();
    expect(refused).toEqual([]);
    component.refusalReason = 'OUT_OF_SCOPE';
    component.refuse();

    expect(accepted.map(s => s.id)).toEqual(['s1']);
    expect(partial.map(s => s.id)).toEqual(['s1']);
    expect(refused).toEqual(['OUT_OF_SCOPE']);
  });

  it('oublie le motif choisi quand la suggestion change', () => {
    show(suggestion());
    component.refusalReason = 'OTHER';
    show(suggestion({ id: 's2' }));
    expect(component.refusalReason).toBe('');
  });

  it('sans le rôle de décider, aucune action ; une décision prise se lit', () => {
    show(suggestion(), false);
    expect(el.querySelectorAll('.actions button').length).toBe(0);
    expect(el.textContent).toContain('Ouvrir le document');

    show(suggestion({ status: 'REFUSED', refusalReason: 'INSUFFICIENT_CONTENT', decidedAt: '2026-12-19T10:00:00Z' }));
    expect(el.textContent).toContain('Refusée le 19/12/2026');
    expect(el.textContent).toContain('Contenu insuffisant');
    show(suggestion({ status: 'ACCEPTED', decidedAt: '2026-12-19T10:00:00Z' }));
    expect(el.textContent).toContain('Acceptée le 19/12/2026');
    show(suggestion({ status: 'ACCEPTED_PARTIAL', decidedAt: '2026-12-19T10:00:00Z' }));
    expect(el.textContent).toContain('Acceptée comme partielle le 19/12/2026');
  });

  it('sans suggestion, rien ne s\'affiche', () => {
    show(null);
    expect(el.querySelector('.detail-card')).toBeNull();
  });
});
