import { provideHttpClient, withInterceptorsFromDi } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { firstValueFrom } from 'rxjs';

import { environment } from '../../../../../environments/environment';
import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { NcRecurrenceSummary } from '../../nc.types';
import { NcRecurrenceSummaryDialogComponent } from './nc-recurrence-summary-dialog.component';

/**
 * Relire un écart antérieur SANS QUITTER la saisie.
 *
 * <p>La fenêtre se lit et ne se modifie pas : on y vient pour trancher « est-ce
 * le même problème ? », puis on revient cocher ou non.
 */
describe('NcRecurrenceSummaryDialogComponent', () => {

  const endpoint = `${environment.apiBaseUrl}/api/v1/nc`;

  const RESUME: NcRecurrenceSummary = {
    id: 'nc-3', reference: 'Ext-NC-2026-0003', title: 'Cote hors tolérance',
    description: 'Trois pièces du lot 41 hors tolérance au contrôle final.',
    severity: 'MINOR', status: 'CLOSED', detectedAt: '2026-03-17T08:00:00Z',
    rootCause: 'Usure de l\'outil de reprise, non suivie au compteur de pièces.',
    capas: [
      { id: 'c-1', reference: 'CAPA-2026-0021', title: 'Suivi du compteur d\'outil',
        status: 'CLOSED' }
    ]
  };

  let http: HttpTestingController;
  let fermer: jasmine.Spy;

  async function monte(): Promise<ComponentFixture<NcRecurrenceSummaryDialogComponent>> {
    TestBed.resetTestingModule();
    fermer = jasmine.createSpy('close');
    await TestBed.configureTestingModule({
      declarations: [NcRecurrenceSummaryDialogComponent],
      imports: [SharedModule, UiModule, NoopAnimationsModule],
      providers: [
        provideHttpClient(withInterceptorsFromDi()),
        provideHttpClientTesting(),
        { provide: MatDialogRef, useValue: { close: fermer } },
        { provide: MAT_DIALOG_DATA, useValue: { ncId: 'nc-3', reference: 'Ext-NC-2026-0003' } }
      ]
    }).compileComponents();

    http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(NcRecurrenceSummaryDialogComponent);
    fixture.detectChanges();
    return fixture;
  }

  afterEach(() => http.verify());

  it('montre le constat, la cause racine et les actions', async () => {
    const fixture = await monte();
    http.expectOne(`${endpoint}/recurrence/nc-3/summary`).flush(RESUME);
    fixture.detectChanges();

    const texte = fixture.nativeElement.textContent as string;
    expect(texte).toContain('Ext-NC-2026-0003');
    expect(texte).toContain('Cote hors tolérance');
    expect(fixture.nativeElement.querySelector('[data-test="recidive-cause-racine"]').textContent)
      .toContain('Usure de l\'outil');
    expect(fixture.nativeElement.querySelectorAll('[data-test="recidive-action"]').length).toBe(1);
    expect(await firstValueFrom(fixture.componentInstance.loading$)).toBeFalse();
  });

  it('dit l\'absence de cause racine comme une absence', async () => {
    const fixture = await monte();
    http.expectOne(`${endpoint}/recurrence/nc-3/summary`)
      .flush({ ...RESUME, rootCause: undefined, capas: [] });
    fixture.detectChanges();

    // L'ABSENCE EST UNE INFORMATION : un ecart sans cause racine n'a pas ete
    // analyse, et c'est un argument pour le reconnaitre -- pas contre.
    expect(fixture.nativeElement.querySelector('[data-test="recidive-cause-racine"]')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('pas été analysé');
    expect(fixture.nativeElement.textContent).toContain('Aucune action');
  });

  it('dit l\'échec plutôt que de rendre une fenêtre vide', async () => {
    const fixture = await monte();
    http.expectOne(`${endpoint}/recurrence/nc-3/summary`)
      .flush({ title: 'introuvable' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    expect(fixture.componentInstance.failed).toBeTrue();
    // Une fenetre vide laisserait croire que l'ecart n'a ni cause ni action,
    // donc qu'il n'a jamais ete traite -- le contraire de la conclusion juste.
    expect(fixture.nativeElement.textContent).toContain('pas pu être lu');
    expect(await firstValueFrom(fixture.componentInstance.loading$)).toBeFalse();
  });

  it('se ferme d\'un seul geste et rend la main au formulaire', async () => {
    const fixture = await monte();
    http.expectOne(`${endpoint}/recurrence/nc-3/summary`).flush(RESUME);
    fixture.detectChanges();

    fixture.nativeElement.querySelector('[data-test="recidive-relecture-fermer"]').click();

    expect(fermer).toHaveBeenCalled();
  });
});
