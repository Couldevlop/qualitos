import { provideHttpClient, withInterceptorsFromDi } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatNativeDateModule } from '@angular/material/core';
import { MatRadioModule } from '@angular/material/radio';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { environment } from '../../../../../environments/environment';
import { AuthService } from '../../../../core/auth/auth.service';
import { DirectoryService } from '../../../../core/directory/directory.service';
import { InMemoryQueueStore, OfflineQueueStore } from '../../../../core/offline/offline-queue.store';
import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { UserPickerModule } from '../../../../shared/user-picker/user-picker.module';
import { ProductsService } from '../../../products/products.service';
import { NcResponse, SimilarNcRow } from '../../nc.types';
import { NcCreateDialogComponent } from './nc-create-dialog.component';

const ANNUAIRE_MUET = {
  search: () => of({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }),
  getByAccount: () => throwError(() => ({ status: 404 }))
};

/**
 * LA RÉCIDIVE SE DÉCLARE À LA SAISIE.
 *
 * <p>La machine propose les écarts antérieurs de même classement ; la personne
 * coche ceux qu'elle reconnaît. Et dès qu'elle en coche un, la date de
 * fabrication devient exigée : c'est elle qui dira si la récidive est née avant
 * ou après la clôture de la CAPA censée l'avoir traitée.
 */
describe('NcCreateDialogComponent — récidive déclarée à la saisie', () => {

  const endpoint = `${environment.apiBaseUrl}/api/v1/nc`;
  const PRODUIT = 'p-1';

  const cree: NcResponse = {
    id: 'nc-9', reference: 'Ext-NC-2026-0004', title: 'Cote hors tolérance',
    category: 'PRODUCT', severity: 'MAJOR', status: 'OPEN', origin: 'EXTERNAL',
    detectedAt: '2026-12-01T08:00:00Z',
    createdAt: '2026-12-01T08:00:00Z', updatedAt: '2026-12-01T08:00:00Z'
  };

  const ANCIEN: SimilarNcRow = {
    id: 'nc-3', reference: 'Ext-NC-2026-0003', title: 'Cote hors tolérance',
    severity: 'MINOR', detectedAt: '2026-03-17T08:00:00Z'
  };
  const AUTRE_ANCIEN: SimilarNcRow = {
    id: 'nc-2', reference: 'Ext-NC-2026-0002', title: 'Cote au-dessus du maxi',
    severity: 'MAJOR', detectedAt: '2026-01-12T08:00:00Z'
  };

  let http: HttpTestingController;
  let fixture: ComponentFixture<NcCreateDialogComponent>;
  let component: NcCreateDialogComponent;
  let prevMock: boolean;
  let dialogOuvert: jasmine.Spy;

  async function monte(): Promise<void> {
    TestBed.resetTestingModule();
    dialogOuvert = jasmine.createSpy('open');
    await TestBed.configureTestingModule({
      declarations: [NcCreateDialogComponent],
      imports: [SharedModule, UiModule, UserPickerModule, MatRadioModule,
                MatDatepickerModule, MatNativeDateModule, NoopAnimationsModule],
      providers: [
        { provide: DirectoryService, useValue: ANNUAIRE_MUET },
        provideHttpClient(withInterceptorsFromDi()),
        provideHttpClientTesting(),
        { provide: OfflineQueueStore, useClass: InMemoryQueueStore },
        { provide: MatDialogRef, useValue: { close: jasmine.createSpy('close') } },
        { provide: MAT_DIALOG_DATA, useValue: { origin: 'EXTERNAL' } },
        { provide: MatDialog, useValue: { open: dialogOuvert } },
        { provide: AuthService, useValue: { snapshot: () => ({ userId: 'u-1' }) } },
        {
          provide: ProductsService,
          useValue: { list: () => of([]), failureModeSuggestions: () => of([]) }
        }
      ]
    }).compileComponents();

    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(NcCreateDialogComponent);
    fixture.detectChanges();
    http.expectOne(`${endpoint}/subcategories`).flush({ entries: [], defaults: true });
    component = fixture.componentInstance;
  }

  /** Pose un classement complet et répond à la recherche de candidats. */
  function classe(candidats: SimilarNcRow[]): void {
    component.form.patchValue({
      category: 'PRODUCT', subcategoryCode: 'PRD-DIM', productId: PRODUIT
    });
    component.chercherSimilaires();
    http.expectOne(
      r => r.url === `${endpoint}/recurrence/similar`
        && r.params.get('category') === 'PRODUCT'
        && r.params.get('nature') === 'PRD-DIM'
        && r.params.get('productId') === PRODUIT
    ).flush(candidats);
    fixture.detectChanges();
  }

  /** Même produit, autre nature : un second classement complet. */
  function reclasse(candidats: SimilarNcRow[]): void {
    component.form.patchValue({ subcategoryCode: 'PRD-ASP' });
    component.chercherSimilaires();
    http.expectOne(r => r.url === `${endpoint}/recurrence/similar`).flush(candidats);
    fixture.detectChanges();
  }

  beforeEach(async () => {
    prevMock = environment.useMockApi;
    environment.useMockApi = false;
    await monte();
  });

  afterEach(() => {
    environment.useMockApi = prevMock;
    http.verify();
  });

  it('ne cherche RIEN tant que le classement est incomplet', () => {
    component.form.patchValue({ category: 'PRODUCT', subcategoryCode: 'PRD-DIM' });
    component.chercherSimilaires();

    // Aucune requête : la question n'a de réponse qu'une fois les trois posés,
    // et l'écran interroge à chaque choix du formulaire.
    http.expectNone(r => r.url === `${endpoint}/recurrence/similar`);
    expect(component.similaires.length).toBe(0);
  });

  it('n\'affiche le bloc que lorsque des candidats existent', () => {
    classe([]);

    expect(fixture.nativeElement.querySelector('[data-test="recidive-bloc"]'))
      .withContext('affiche vide, il poserait une question sans reponse')
      .toBeNull();

    reclasse([ANCIEN]);
    expect(fixture.nativeElement.querySelector('[data-test="recidive-bloc"]')).not.toBeNull();
  });

  it('n\'exige la date de fabrication qu\'une fois une récidive reconnue', () => {
    classe([ANCIEN]);

    expect(component.form.controls.manufacturedOn.hasError('required'))
      .withContext('la plupart des ecarts ne sont pas des reprises')
      .toBeFalse();

    component.basculerRecidive(ANCIEN.id);

    expect(component.recidiveDeclaree).toBeTrue();
    expect(component.form.controls.manufacturedOn.hasError('required'))
      .withContext('sans cette date, une recidive declaree ne mesure rien')
      .toBeTrue();
  });

  it('relâche l\'exigence quand on décoche', () => {
    classe([ANCIEN]);
    component.basculerRecidive(ANCIEN.id);
    component.basculerRecidive(ANCIEN.id);

    expect(component.recidiveDeclaree).toBeFalse();
    expect(component.form.controls.manufacturedOn.hasError('required')).toBeFalse();
  });

  it('transmet les écarts reconnus et le jour TEL QU\'IL A ÉTÉ CHOISI', () => {
    classe([ANCIEN, AUTRE_ANCIEN]);
    component.basculerRecidive(ANCIEN.id);
    component.basculerRecidive(AUTRE_ANCIEN.id);
    component.form.patchValue({
      title: 'Cote hors tolérance',
      description: 'Deux pièces du lot 88 hors tolérance au contrôle de réception.',
      severity: 'MAJOR',
      // Un 17 mars choisi tot le matin : `toISOString()` l'aurait ramene au
      // 16 mars sous un fuseau a l'est, et le partage « avant ou apres la
      // cloture » se serait joue sur un jour qui n'a pas ete saisi.
      manufacturedOn: new Date(2026, 2, 17, 2, 0, 0),
      batchNumber: ' LOT-88 '
    });

    component.submit();

    const envoi = http.expectOne(endpoint);
    expect(envoi.request.body.recurrenceOfNcIds).toEqual([ANCIEN.id, AUTRE_ANCIEN.id]);
    expect(envoi.request.body.manufacturedOn).toBe('2026-03-17');
    expect(envoi.request.body.batchNumber).toBe('LOT-88');
    envoi.flush(cree);
  });

  it('n\'envoie aucune récidive quand rien n\'est coché', () => {
    classe([ANCIEN]);
    component.form.patchValue({
      title: 'Cote hors tolérance',
      description: 'Une pièce hors tolérance au contrôle de réception.',
      severity: 'MAJOR'
    });

    component.submit();

    const envoi = http.expectOne(endpoint);
    expect(envoi.request.body.recurrenceOfNcIds).toBeUndefined();
    expect(envoi.request.body.manufacturedOn).toBeUndefined();
    envoi.flush(cree);
  });

  it('oublie un écart coché qui n\'est plus proposé', () => {
    classe([ANCIEN, AUTRE_ANCIEN]);
    component.basculerRecidive(AUTRE_ANCIEN.id);
    expect(component.estReconnu(AUTRE_ANCIEN.id)).toBeTrue();

    reclasse([ANCIEN]);

    expect(component.estReconnu(AUTRE_ANCIEN.id))
      .withContext('il serait parti en lien sans plus etre visible a l\'ecran')
      .toBeFalse();
    expect(component.recidiveDeclaree).toBeFalse();
  });

  it('oublie tout quand le classement redevient incomplet', () => {
    classe([ANCIEN]);
    component.basculerRecidive(ANCIEN.id);

    component.form.patchValue({ productId: '' });
    component.chercherSimilaires();

    expect(component.similaires.length).toBe(0);
    expect(component.recidiveDeclaree).toBeFalse();
    expect(component.form.controls.manufacturedOn.hasError('required')).toBeFalse();
  });

  it('ouvre la relecture d\'un écart antérieur sans quitter la saisie', () => {
    classe([ANCIEN]);

    component.relire(ANCIEN);

    expect(dialogOuvert).toHaveBeenCalled();
    const options = dialogOuvert.calls.mostRecent().args[1];
    expect(options.data).toEqual({ ncId: ANCIEN.id, reference: ANCIEN.reference });
    // La saisie reste : la relecture ne ferme pas le formulaire.
    expect(component.form.controls.subcategoryCode.value).toBe('PRD-DIM');
  });

  it('ne redemande pas le même classement deux fois', () => {
    classe([ANCIEN]);

    component.chercherSimilaires();

    // Aucun second appel : rouvrir le selecteur sur le meme produit relancait
    // la recherche pour rien.
    http.expectNone(r => r.url === `${endpoint}/recurrence/similar`);
    expect(component.similaires.length).toBe(1);
  });

  it('un échec de recherche laisse le formulaire utilisable', () => {
    component.form.patchValue({
      category: 'PRODUCT', subcategoryCode: 'PRD-DIM', productId: PRODUIT
    });
    component.chercherSimilaires();
    http.expectOne(r => r.url === `${endpoint}/recurrence/similar`)
      .flush({ title: 'boom' }, { status: 500, statusText: 'Server Error' });

    expect(component.cherchantSimilaires).toBeFalse();
    expect(component.similaires.length).toBe(0);
    expect(component.form.controls.manufacturedOn.hasError('required'))
      .withContext('une recherche en panne ne doit pas exiger une date')
      .toBeFalse();
  });

  it('ignore la réponse tardive d\'une recherche abandonnée', () => {
    component.form.patchValue({
      category: 'PRODUCT', subcategoryCode: 'PRD-DIM', productId: PRODUIT
    });
    component.chercherSimilaires();
    const abandonnee = http.expectOne(r => r.url === `${endpoint}/recurrence/similar`);

    // La nature change avant que la premiere reponse n'arrive.
    component.form.patchValue({ subcategoryCode: 'PRD-ASP' });
    component.chercherSimilaires();
    const courante = http.expectOne(r => r.url === `${endpoint}/recurrence/similar`);

    abandonnee.flush([AUTRE_ANCIEN]);
    courante.flush([ANCIEN]);

    // La reponse lente de la recherche abandonnee ecrasait la liste de la
    // recherche en cours, et proposait les ecarts d'une autre nature.
    expect(component.similaires).toEqual([ANCIEN]);
  });

  it('cache le lot derrière un bouton, et l\'oublie avec la question', () => {
    classe([ANCIEN]);
    component.basculerRecidive(ANCIEN.id);
    fixture.detectChanges();

    expect(component.lotDemande)
      .withContext('facultatif, il n\'a pas a occuper une place a cote d\'une question obligatoire')
      .toBeFalse();
    expect(fixture.nativeElement.querySelector('[data-test="recidive-lot"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-test="recidive-lot-bouton"]')).not.toBeNull();

    component.demanderLeLot();
    component.form.patchValue({ batchNumber: 'LOT-88' });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-test="recidive-lot"]')).not.toBeNull();

    // L'ecart cesse d'etre une reprise : un lot que plus rien ne lit ne reste pas.
    component.basculerRecidive(ANCIEN.id);
    component.form.patchValue({ productId: '' });
    component.chercherSimilaires();

    expect(component.lotDemande).toBeFalse();
    expect(component.form.getRawValue().batchNumber).toBe('');
  });

  it('changer de famille efface les candidats du classement précédent', () => {
    classe([ANCIEN]);
    component.basculerRecidive(ANCIEN.id);

    component.onCategoryChange();

    expect(component.similaires.length).toBe(0);
    expect(component.recidiveDeclaree).toBeFalse();
  });
});
