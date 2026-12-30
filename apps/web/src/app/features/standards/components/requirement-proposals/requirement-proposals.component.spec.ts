import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { CommonModule } from '@angular/common';
import { Subject, of, throwError } from 'rxjs';

import { StandardsSuggestionsService } from '../../../standards-suggestions/standards-suggestions.service';
import { RequirementProposal } from '../../../standards-suggestions/standards-suggestions.types';
import { RequirementProposalsComponent } from './requirement-proposals.component';

describe('RequirementProposalsComponent', () => {
  let fixture: ComponentFixture<RequirementProposalsComponent>;
  let suggestions: jasmine.SpyObj<StandardsSuggestionsService>;
  const el = () => fixture.nativeElement as HTMLElement;
  const items = () => Array.from(el().querySelectorAll<HTMLButtonElement>('.proposals__item'));

  const PROPOSAL: RequirementProposal = {
    outcome: 'PROPOSED', documentTitle: 'Traçabilité',
    requirements: [
      { id: 'r2', code: '8.5.2', clauseTitle: 'Production', text: 'Identifier les éléments' },
      { id: 'r1', code: '8.4.1', clauseTitle: 'Achats', text: 'Maîtriser les achats' }
    ],
    citedIds: ['r2']
  };

  function set(inputs: Record<string, unknown>): void {
    Object.entries(inputs).forEach(([k, v]) => fixture.componentRef.setInput(k, v));
    fixture.detectChanges();
  }

  beforeEach(async () => {
    suggestions = jasmine.createSpyObj<StandardsSuggestionsService>('StandardsSuggestionsService',
      ['proposeForDocument', 'proposeForFile']);
    suggestions.proposeForDocument.and.returnValue(of(PROPOSAL));
    suggestions.proposeForFile.and.returnValue(of(PROPOSAL));
    await TestBed.configureTestingModule({
      declarations: [RequirementProposalsComponent],
      imports: [CommonModule, MatProgressSpinnerModule],
      providers: [{ provide: StandardsSuggestionsService, useValue: suggestions }]
    }).compileComponents();
    fixture = TestBed.createComponent(RequirementProposalsComponent);
    set({ adoptionId: 'ad1' });
  });

  it('ne demande rien sans pièce, ni quand une exigence est déjà choisie', () => {
    expect(el().querySelector('section')).toBeNull();
    set({ requirementId: 'r1', documentId: 'doc1' });
    expect(suggestions.proposeForDocument).not.toHaveBeenCalled();
    expect(el().querySelector('section')).toBeNull();
  });

  it('montre les exigences dans l\'ordre reçu, sans en présélectionner, et rend celle choisie', () => {
    const picked: string[] = [];
    fixture.componentInstance.picked.subscribe(id => picked.push(id));
    set({ documentId: 'doc1' });

    expect(suggestions.proposeForDocument).toHaveBeenCalledOnceWith('ad1', 'doc1');
    expect(items().map(i => i.querySelector('.proposals__code')!.textContent)).toEqual(['8.5.2 · Production', '8.4.1 · Achats']);
    expect(items().every(i => i.getAttribute('aria-pressed') === 'false')).toBeTrue();
    expect(el().textContent).toContain('Traçabilité');
    expect(el().textContent).toContain('pas un verdict');
    expect(items().map(i => !!i.querySelector('[data-test=clause-citee]'))).toEqual([true, false]);

    items()[0].click();
    expect(picked).toEqual(['r2']);
    set({ requirementId: 'r2' });
    expect(items()[0].getAttribute('aria-pressed')).toBe('true');
    expect(suggestions.proposeForDocument).toHaveBeenCalledTimes(1);
  });

  it('lit un fichier choisi, et oublie la réponse d\'une pièce remplacée', () => {
    const slow = new Subject<RequirementProposal>();
    suggestions.proposeForDocument.and.returnValue(slow);
    set({ documentId: 'doc1' });
    expect(el().querySelector('mat-progress-spinner')).not.toBeNull();

    const file = new File(['x'], 'PV.pdf');
    set({ documentId: '', file });
    expect(suggestions.proposeForFile).toHaveBeenCalledOnceWith('ad1', file);
    expect(slow.observed).toBeFalse();
    expect(items().length).toBe(2);

    set({ file: null });
    expect(el().querySelector('section')).toBeNull();
  });

  it('dit qu\'un document est illisible ou que la recherche a échoué, et renvoie à la liste', () => {
    suggestions.proposeForDocument.and.returnValue(
      of({ outcome: 'DOCUMENT_UNREADABLE', documentTitle: '', requirements: [], citedIds: [] }));
    set({ documentId: 'doc1' });
    expect(el().textContent).toContain('n\'a pas pu être lu');

    suggestions.proposeForDocument.and.returnValue(
      of({ outcome: 'AI_NOT_ALLOWED', documentTitle: '', requirements: [], citedIds: [] }));
    set({ documentId: 'doc3' });
    expect(el().textContent).toContain("n'est pas envoyé à l'IA");

    suggestions.proposeForDocument.and.returnValue(throwError(() => ({ status: 502 })));
    set({ documentId: 'doc2' });
    expect(el().textContent).toContain('n\'a pas abouti');
    expect(items().length).toBe(0);
  });
});
