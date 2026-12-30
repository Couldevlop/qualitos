import { CommonModule } from '@angular/common';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { Subject, of, throwError } from 'rxjs';

import { StandardsSuggestionsService } from '../../../standards-suggestions/standards-suggestions.service';
import { SharedClause, SharedClauses } from '../../../standards-suggestions/standards-suggestions.types';
import { SharedStandardsComponent } from './shared-standards.component';

describe('SharedStandardsComponent', () => {
  let fixture: ComponentFixture<SharedStandardsComponent>;
  let suggestions: jasmine.SpyObj<StandardsSuggestionsService>;
  let picks: SharedClause[][];
  const el = () => fixture.nativeElement as HTMLElement;
  const items = () => Array.from(el().querySelectorAll<HTMLElement>('[data-test=norme-partagee]'));

  function clause(over: Partial<SharedClause> = {}): SharedClause {
    return {
      adoptionId: 'ems', standardCode: 'iso-14001', standardName: 'ISO 14001', clauseCode: '7.2',
      clauseTitle: 'Compétences', origin: 'CATALOGUE',
      requirements: [{ id: 'e72', code: '7.2', clauseTitle: 'Compétences', text: 'Assurer la compétence' }], ...over
    };
  }

  function set(inputs: Record<string, unknown>): void {
    Object.entries(inputs).forEach(([k, v]) => fixture.componentRef.setInput(k, v));
    fixture.detectChanges();
  }

  beforeEach(async () => {
    suggestions = jasmine.createSpyObj<StandardsSuggestionsService>('StandardsSuggestionsService',
      ['sharedClauses', 'compareClauses']);
    suggestions.sharedClauses.and.returnValue(of({ shared: [clause()], toCompare: ['as'] }));
    suggestions.compareClauses.and.returnValue(of([clause({ adoptionId: 'as', standardName: 'AS9100', origin: 'CLOSE_BY_AI' })]));
    await TestBed.configureTestingModule({
      declarations: [SharedStandardsComponent],
      imports: [CommonModule, MatCheckboxModule, MatProgressSpinnerModule],
      providers: [{ provide: StandardsSuggestionsService, useValue: suggestions }]
    }).compileComponents();
    fixture = TestBed.createComponent(SharedStandardsComponent);
    picks = [];
    fixture.componentInstance.picksChange.subscribe(p => picks.push(p));
    set({ adoptionId: 'qms' });
  });

  it('ne cherche rien sans exigence', () => {
    expect(suggestions.sharedClauses).not.toHaveBeenCalled();
    expect(el().querySelector('section')).toBeNull();
  });

  it('montre le catalogue puis l\'IA, dit l\'origine, ne coche rien et rend ce qui est coché', () => {
    set({ requirementId: 'r72' });

    expect(suggestions.sharedClauses).toHaveBeenCalledOnceWith('qms', 'r72');
    expect(suggestions.compareClauses).toHaveBeenCalledOnceWith('qms', 'r72', ['as']);
    expect(items().length).toBe(2);
    expect(items()[0].textContent).toContain('ISO 14001 · 7.2 Compétences');
    expect(items()[0].textContent).toContain('Équivalence du catalogue');
    expect(items()[1].textContent).toContain('à vérifier');
    const boxes = items().map(i => i.querySelector<HTMLInputElement>('input[type=checkbox]')!);
    expect(boxes.some(b => b.checked)).toBeFalse();
    expect(picks.at(-1)).toEqual([]);

    boxes[1].click();
    expect(picks.at(-1)!.map(p => p.adoptionId)).toEqual(['as']);
    boxes[0].click();
    expect(picks.at(-1)!.map(p => p.adoptionId)).toEqual(['ems', 'as']);
    boxes[1].click();
    expect(picks.at(-1)!.map(p => p.adoptionId)).toEqual(['ems']);
  });

  it('compare les normes par lots de cinq, l\'un après l\'autre', () => {
    const first = new Subject<SharedClause[]>();
    suggestions.sharedClauses.and.returnValue(of({ shared: [], toCompare: ['a', 'b', 'c', 'd', 'e', 'f'] }));
    suggestions.compareClauses.and.returnValues(first, of([]));
    set({ requirementId: 'r72' });
    expect(suggestions.compareClauses).toHaveBeenCalledOnceWith('qms', 'r72', ['a', 'b', 'c', 'd', 'e']);
    expect(el().querySelector('mat-progress-spinner')).not.toBeNull();

    first.next([]);
    first.complete();
    fixture.detectChanges();
    expect(suggestions.compareClauses.calls.mostRecent().args[2]).toEqual(['f']);
    expect(el().querySelector('[data-test=aucune-norme-partagee]')).not.toBeNull();
  });

  it('oublie les choix et la recherche en cours quand l\'exigence change', () => {
    set({ requirementId: 'r72' });
    items()[0].querySelector<HTMLInputElement>('input')!.click();

    const slow = new Subject<SharedClauses>();
    suggestions.sharedClauses.and.returnValue(slow);
    set({ requirementId: 'r73' });
    expect(picks.at(-1)).toEqual([]);
    expect(items().length).toBe(0);

    set({ requirementId: '' });
    expect(slow.observed).toBeFalse();
    expect(el().querySelector('section')).toBeNull();
  });

  it('garde ce qui est trouvé et dit la liste incomplète quand l\'IA échoue', () => {
    suggestions.compareClauses.and.returnValue(throwError(() => ({ status: 502 })));
    set({ requirementId: 'r72' });
    expect(items().length).toBe(1);
    expect(el().textContent).toContain('peut être incomplète');
    expect(el().querySelector('mat-progress-spinner')).toBeNull();
  });
});
