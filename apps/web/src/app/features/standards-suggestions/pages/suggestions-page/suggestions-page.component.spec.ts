import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';

import { AuthService } from '../../../../core/auth/auth.service';
import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { StandardsSuggestionsSharedModule } from '../../standards-suggestions-shared.module';
import { StandardsSuggestionsService } from '../../standards-suggestions.service';
import { EvidenceSuggestion, SuggestionOverview } from '../../standards-suggestions.types';
import { SuggestionsPageComponent } from './suggestions-page.component';

function suggestion(over: Partial<EvidenceSuggestion> = {}): EvidenceSuggestion {
  return {
    id: 's1', status: 'PENDING', sourceEvidenceId: 'ev1', documentId: 'doc1',
    documentTitle: 'Politique qualité v3.2', documentVersionId: 'v3', documentVersionNumber: 3,
    documentVersionStatus: 'APPROVED', documentSigned: true,
    sourceStandardCode: 'iso-9001', sourceClauseCode: '5.2',
    targetStandardCode: 'iso-14001', targetClauseCode: '5.2', linkType: 'EQUIVALENT', linkConfidence: 90,
    verdict: 'PARTIAL', confidence: 92, justification: 'La politique ne mentionne pas l\'environnement.',
    passage: 'Nous nous engageons à satisfaire nos clients', passagePage: 2,
    missing: ['Engagement de prévention de la pollution'], textTruncated: false,
    createdAt: '2026-12-18T09:00:00Z', decidedAt: null, refusalReason: null,
    ...over
  };
}

function overview(over: Partial<SuggestionOverview> = {}): SuggestionOverview {
  return {
    pending: [suggestion(), suggestion({ id: 's2', verdict: 'FITS', confidence: 88, missing: [] })],
    validated: [suggestion({ id: 's3', status: 'ACCEPTED', verdict: 'FITS', decidedAt: '2026-12-17T10:00:00Z' })],
    refused: [suggestion({ id: 's4', status: 'REFUSED', refusalReason: 'OUT_OF_SCOPE', decidedAt: '2026-12-17T10:00:00Z' })],
    tooWeak: [suggestion({ id: 's5', status: 'NOT_PROPOSED', linkType: 'RELATED', linkConfidence: 90, verdict: null,
      documentTitle: 'Registre des risques', targetStandardCode: 'iso-45001', targetClauseCode: '6.1' })],
    counters: { pending: 2, pendingFits: 1, pendingPartial: 1 },
    compliance: { provenPercent: 64, pendingPoints: 9 },
    targetStandards: ['iso-14001', 'iso-45001'],
    ...over
  };
}

describe('SuggestionsPageComponent', () => {
  let fixture: ComponentFixture<SuggestionsPageComponent>;
  let component: SuggestionsPageComponent;
  let el: HTMLElement;
  let svc: jasmine.SpyObj<StandardsSuggestionsService>;
  let snack: jasmine.SpyObj<MatSnackBar>;
  let roles: string[];

  async function create(): Promise<void> {
    await TestBed.configureTestingModule({
      declarations: [SuggestionsPageComponent],
      imports: [SharedModule, UiModule, FormsModule, StandardsSuggestionsSharedModule, NoopAnimationsModule],
      providers: [
        { provide: StandardsSuggestionsService, useValue: svc },
        { provide: MatSnackBar, useValue: snack },
        { provide: AuthService, useValue: { hasAnyRole: (r: string[]) => roles.some(x => r.includes(x)) } },
        provideRouter([])
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(SuggestionsPageComponent);
    component = fixture.componentInstance;
    el = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
  }

  beforeEach(() => {
    svc = jasmine.createSpyObj<StandardsSuggestionsService>('StandardsSuggestionsService',
      ['overview', 'accept', 'acceptAsPartial', 'refuse']);
    svc.overview.and.returnValue(of(overview()));
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);
    roles = ['QUALITY_MANAGER'];
  });

  it('montre compteurs, conformité, onglets et le détail de la première suggestion', async () => {
    await create();
    const text = el.textContent ?? '';
    expect(text).toContain('Suggestions de rattachement de preuves');
    expect(text).toContain('En attente de validation');
    expect(text).toContain('Prouvé 64 %');
    expect(text).toContain('+9 points possibles');
    expect(text).toContain("Une suggestion n'entre pas dans le calcul de conformité");
    expect(text).toContain('En attente (2)');
    expect(text).toContain('ISO 9001 §5.2 → ISO 14001 §5.2');
    expect(text).toContain('Détail de la suggestion');
    expect(text).toContain('Lien catalogue : Équivalente');
    expect(text).toContain('Confiance de l\'IA 92 %');
    expect(text).toContain('Version approuvée, signée');
    expect(text).toContain('Verdict : Partiel');
    expect(text).toContain('page 2');
    expect(text).toContain('Engagement de prévention de la pollution');
    expect(text).toContain('Chaque décision est tracée : qui, quand, motif, version du document.');
    expect(text).toContain('Aucune suggestion pour :');
    expect(text).toContain('Registre des risques → ISO 45001 §6.1');
  });

  it('un verdict partiel ne s\'accepte que comme partiel', async () => {
    await create();
    const labels = Array.from(el.querySelectorAll('.actions button')).map(b => b.textContent?.trim());
    expect(labels).toEqual(['Accepter comme partielle', 'Refuser']);
  });

  it('un verdict « Convient » s\'accepte en entier ou comme partiel', async () => {
    svc.accept.and.returnValue(of(suggestion({ status: 'ACCEPTED' })));
    await create();
    component.select(component.overview!.pending[1]);
    fixture.detectChanges();
    const labels = Array.from(el.querySelectorAll('.actions button')).map(b => b.textContent?.trim());
    expect(labels).toEqual(['Accepter', 'Accepter comme partielle', 'Refuser']);

    component.accept();
    expect(svc.accept).toHaveBeenCalledWith('s2');
    expect(svc.overview).toHaveBeenCalledTimes(2);
    expect(snack.open).toHaveBeenCalled();
  });

  it('accepte comme partielle', async () => {
    svc.acceptAsPartial.and.returnValue(of(suggestion({ status: 'ACCEPTED_PARTIAL' })));
    await create();
    component.acceptAsPartial();
    expect(svc.acceptAsPartial).toHaveBeenCalledWith('s1');
  });

  it('un refus part avec le motif choisi dans la carte', async () => {
    svc.refuse.and.returnValue(of(suggestion({ status: 'REFUSED' })));
    await create();
    const refuseButton = Array.from(el.querySelectorAll<HTMLButtonElement>('.actions button'))
      .find(b => b.textContent?.trim() === 'Refuser')!;
    expect(refuseButton.disabled).toBeTrue();

    const select = el.querySelector<HTMLSelectElement>('.refuse__select')!;
    select.value = 'INSUFFICIENT_CONTENT';
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    refuseButton.click();
    expect(svc.refuse).toHaveBeenCalledWith('s1', 'INSUFFICIENT_CONTENT');
  });

  it('rapporte le refus du serveur sans perdre la sélection', async () => {
    svc.acceptAsPartial.and.returnValue(throwError(() => ({ status: 409, error: { detail: 'La preuve d\'origine a été retirée' } })));
    await create();
    component.acceptAsPartial();
    expect(snack.open.calls.mostRecent().args[0]).toBe('La preuve d\'origine a été retirée');
    expect(component.selected?.id).toBe('s1');
    expect(component.busy).toBeFalse();

    svc.acceptAsPartial.and.returnValue(throwError(() => ({ status: 500 })));
    component.acceptAsPartial();
    expect(snack.open.calls.mostRecent().args[0]).toContain("n'a pas pu être enregistrée");
  });

  it('sans rôle de décision, la suggestion se lit mais ne se tranche pas', async () => {
    roles = ['USER'];
    await create();
    expect(el.querySelectorAll('.actions button').length).toBe(0);
    expect(el.textContent).toContain('Ouvrir le document');
  });

  it('change d\'onglet et dit la décision prise', async () => {
    await create();
    component.showTab('refused');
    fixture.detectChanges();
    expect(component.selected?.id).toBe('s4');
    expect(el.textContent).toContain('Hors périmètre');

    component.showTab('validated');
    fixture.detectChanges();
    expect(component.selected?.id).toBe('s3');
    expect(el.textContent).toContain('Acceptée le 17/12/2026');
  });

  it('filtre par norme cible', async () => {
    await create();
    component.targetStandard = 'iso-14001';
    component.load();
    expect(svc.overview).toHaveBeenCalledWith('iso-14001');
  });

  it('signale un chargement raté', async () => {
    svc.overview.and.returnValue(throwError(() => ({ status: 500 })));
    await create();
    expect(component.failed).toBeTrue();
    expect(component.rows).toEqual([]);
    expect(el.textContent).toContain("n'ont pas pu être chargées");
  });

  it('cache la conformité quand aucune norme n\'est adoptée, et la page sans passage paginé', async () => {
    svc.overview.and.returnValue(of(overview({
      compliance: { provenPercent: null, pendingPoints: 0 },
      pending: [suggestion({ passagePage: null })]
    })));
    await create();
    expect(el.textContent).not.toContain('Prouvé');
    expect(el.textContent).not.toContain('· page');
  });
});
