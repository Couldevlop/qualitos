import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormBuilder } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { Subject, of, throwError } from 'rxjs';

import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { NcService } from '../../../nc/nc.service';
import { SuppliersService } from '../../suppliers.service';
import { NonConformityResponse, SimilarSupplierNcRow } from '../../suppliers.types';
import { SuppliersNcDialogComponent } from './suppliers-nc-dialog.component';

const NATURES = [
  { code: 'PRD-DIM', category: 'PRODUCT' as const, label: 'Cote hors tolerance' },
  { code: 'PRD-ASP', category: 'PRODUCT' as const, label: 'Defaut d\'aspect' },
  { code: 'PRO-DER', category: 'PROCESS' as const, label: 'Derive de parametre' }
];

const CATALOGUE = { subcategories: () => of({ entries: NATURES, defaults: true }) };

/**
 * LE CLASSEMENT ET LA RÉCIDIVE D'UN ÉCART FOURNISSEUR.
 *
 * <p>Un écart fournisseur ne portait que sa référence de pièce et son lot : on
 * savait de qui et sur quoi il venait, jamais de quel ordre il était. La
 * catégorie et la nature du constat répondent à cela, et ce sont elles qui
 * permettent de dire « c'est le même problème qu'en mars ».
 *
 * <p>LE FOURNISSEUR FAIT PARTIE DE LA QUESTION : deux fournisseurs peuvent
 * livrer la même pièce avec le même défaut sans que ce soit le même problème.
 */
describe('SuppliersNcDialogComponent — classement et récidive', () => {

  const ANCIEN: SimilarSupplierNcRow = {
    id: 'snc-3', reference: 'Sup-NC-2026-0003', description: 'Jeu au montage',
    severity: 'MAJOR', status: 'RESOLVED', detectedOn: '2026-03-17'
  };
  const AUTRE_ANCIEN: SimilarSupplierNcRow = {
    id: 'snc-2', reference: 'Sup-NC-2026-0002', description: 'Cote au-dessus du maxi',
    severity: 'MINOR', status: 'RESOLVED', detectedOn: '2026-01-12'
  };

  let fixture: ComponentFixture<SuppliersNcDialogComponent>;
  let component: SuppliersNcDialogComponent;
  let svc: jasmine.SpyObj<SuppliersService>;
  let ref: jasmine.SpyObj<MatDialogRef<SuppliersNcDialogComponent, NonConformityResponse>>;
  let snack: jasmine.SpyObj<MatSnackBar>;

  beforeEach(async () => {
    TestBed.resetTestingModule();
    svc = jasmine.createSpyObj<SuppliersService>('SuppliersService',
      ['addNc', 'updateNc', 'similarNcs']);
    svc.similarNcs.and.returnValue(of([]));
    ref = jasmine.createSpyObj('MatDialogRef', ['close']);
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);
    await TestBed.configureTestingModule({
      declarations: [SuppliersNcDialogComponent],
      imports: [SharedModule, UiModule, NoopAnimationsModule],
      providers: [
        { provide: SuppliersService, useValue: svc },
        { provide: NcService, useValue: CATALOGUE },
        { provide: MatDialogRef, useValue: ref },
        { provide: MatSnackBar, useValue: snack },
        { provide: MAT_DIALOG_DATA, useValue: { supplierId: 's-1' } }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(SuppliersNcDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  /** Pose les quatre critères et rend les candidats annoncés. */
  function classe(candidats: SimilarSupplierNcRow[]): void {
    svc.similarNcs.and.returnValue(of(candidats));
    component.form.patchValue({
      category: 'PRODUCT', natureCode: 'PRD-DIM', partNumber: ' PN-7 '
    });
    component.chercherSimilaires();
    fixture.detectChanges();
  }

  it('propose les natures de la famille choisie, et elles seules', () => {
    component.form.patchValue({ category: 'PRODUCT' });

    expect(component.subcategoryChoices.map(n => n.code)).toEqual(['PRD-DIM', 'PRD-ASP']);
    // Les familles sans nature au catalogue ne sont pas proposees : choisir une
    // famille vide ouvrirait une liste de natures vide, sans rien dire.
    expect(component.categoryChoices).toEqual(['PRODUCT', 'PROCESS']);
  });

  it('changer de famille efface la nature retenue', () => {
    classe([ANCIEN]);
    component.basculerRecidive(ANCIEN.id);

    component.onCategoryChange();

    // Sans cela, l'ecran afficherait une famille et partirait avec la nature
    // d'une autre, sans que personne ne puisse le voir.
    expect(component.form.getRawValue().natureCode).toBe('');
    expect(component.similaires.length).toBe(0);
    expect(component.recidiveDeclaree).toBeFalse();
  });

  it('ne cherche RIEN tant que les quatre critères ne sont pas posés', () => {
    component.form.patchValue({ category: 'PRODUCT', natureCode: 'PRD-DIM' });
    component.chercherSimilaires();

    expect(svc.similarNcs)
      .withContext('interroger la base sur un classement incomplet est un cout pour rien')
      .not.toHaveBeenCalled();
    expect(component.similaires.length).toBe(0);
  });

  it('interroge sur le fournisseur, le classement et la pièce NETTOYÉE', () => {
    classe([ANCIEN]);

    expect(svc.similarNcs).toHaveBeenCalledWith('s-1', 'PRODUCT', 'PRD-DIM', 'PN-7', undefined);
    expect(component.similaires).toEqual([ANCIEN]);
    expect(component.cherchantSimilaires).toBeFalse();
  });

  it('n\'affiche le bloc que lorsque des candidats existent', () => {
    classe([]);
    expect(fixture.nativeElement.querySelector('[data-test="supplier-recidive-bloc"]'))
      .withContext('affiche vide, il poserait une question sans reponse')
      .toBeNull();

    svc.similarNcs.and.returnValue(of([ANCIEN]));
    component.form.patchValue({ natureCode: 'PRD-ASP' });
    component.chercherSimilaires();
    fixture.detectChanges();

    const bloc = fixture.nativeElement.querySelector('[data-test="supplier-recidive-bloc"]');
    expect(bloc).not.toBeNull();
    // La reference ET le descriptif : l'un se cite, l'autre fait reconnaitre.
    expect(bloc.textContent).toContain('Sup-NC-2026-0003');
    expect(bloc.textContent).toContain('Jeu au montage');
  });

  it('transmet les écarts reconnus avec le nouvel écart', () => {
    classe([ANCIEN, AUTRE_ANCIEN]);
    component.basculerRecidive(ANCIEN.id);
    component.basculerRecidive(AUTRE_ANCIEN.id);
    component.form.patchValue({
      detectedOn: '2026-12-06', severity: 'CRITICAL', partQuantity: 4
    });
    svc.addNc.and.returnValue(of({ id: 'snc-9' } as NonConformityResponse));

    component.submit();

    const corps = svc.addNc.calls.mostRecent().args[1];
    expect(corps.recurrenceOfNcIds).toEqual([ANCIEN.id, AUTRE_ANCIEN.id]);
    expect(corps.category).toBe('PRODUCT');
    expect(corps.natureCode).toBe('PRD-DIM');
  });

  it('n\'envoie aucune récidive quand rien n\'est coché', () => {
    classe([ANCIEN]);
    component.form.patchValue({
      detectedOn: '2026-12-06', severity: 'MAJOR', partQuantity: 2
    });
    svc.addNc.and.returnValue(of({ id: 'snc-9' } as NonConformityResponse));

    component.submit();

    expect(svc.addNc.calls.mostRecent().args[1].recurrenceOfNcIds).toBeUndefined();
  });

  it('oublie un écart coché qui n\'est plus proposé', () => {
    classe([ANCIEN, AUTRE_ANCIEN]);
    component.basculerRecidive(AUTRE_ANCIEN.id);
    expect(component.estReconnu(AUTRE_ANCIEN.id)).toBeTrue();

    svc.similarNcs.and.returnValue(of([ANCIEN]));
    component.form.patchValue({ natureCode: 'PRD-ASP' });
    component.chercherSimilaires();

    expect(component.estReconnu(AUTRE_ANCIEN.id))
      .withContext('il serait parti en lien sans plus etre visible a l\'ecran')
      .toBeFalse();
  });

  it('ne redemande pas le même classement deux fois', () => {
    classe([ANCIEN]);
    const appels = svc.similarNcs.calls.count();

    component.chercherSimilaires();

    expect(svc.similarNcs.calls.count()).toBe(appels);
  });

  it('un échec de recherche laisse le formulaire utilisable', () => {
    svc.similarNcs.and.returnValue(throwError(() => ({ status: 500 })));
    component.form.patchValue({
      category: 'PRODUCT', natureCode: 'PRD-DIM', partNumber: 'PN-7'
    });
    component.chercherSimilaires();

    expect(component.cherchantSimilaires).toBeFalse();
    expect(component.similaires.length).toBe(0);
    expect(component.recidiveDeclaree).toBeFalse();
  });

  it('ne propose AUCUNE récidive en modification', () => {
    const existant = {
      id: 'snc-7', supplierId: 's-1', status: 'OPEN', detectedOn: '2026-11-02',
      severity: 'MAJOR', partNumber: 'PN-7', partQuantity: 1,
      category: 'PRODUCT' as const, natureCode: 'PRD-DIM',
      eightDRequested: false, eightDReceived: false
    } as NonConformityResponse;
    svc.similarNcs.and.returnValue(of([ANCIEN]));

    const edit = new SuppliersNcDialogComponent(
      TestBed.inject(FormBuilder), svc, CATALOGUE as never, snack, ref,
      { supplierId: 's-1', nc: existant });
    edit.chercherSimilaires();

    // La mise a jour n'emporte pas les coches : une case qui ne produit rien
    // mentirait a l'ecran.
    expect(svc.similarNcs).not.toHaveBeenCalled();
    expect(edit.similaires.length).toBe(0);
  });

  it('ignore la réponse tardive d\'une recherche abandonnée', () => {
    const lente = new Subject<SimilarSupplierNcRow[]>();
    svc.similarNcs.and.returnValue(lente.asObservable());
    component.form.patchValue({
      category: 'PRODUCT', natureCode: 'PRD-DIM', partNumber: 'PN-7'
    });
    component.chercherSimilaires();

    // La nature change avant que la premiere reponse n'arrive.
    svc.similarNcs.and.returnValue(of([ANCIEN]));
    component.form.patchValue({ natureCode: 'PRD-ASP' });
    component.chercherSimilaires();

    lente.next([AUTRE_ANCIEN]);
    lente.complete();

    expect(component.similaires).toEqual([ANCIEN]);
  });

  it('n\'impose PAS le classement à un écart saisi avant qu\'il existe', () => {
    const ancien = {
      id: 'snc-7', supplierId: 's-1', status: 'OPEN', detectedOn: '2026-02-01',
      severity: 'MINOR', partNumber: 'PN-1', partQuantity: 3,
      eightDRequested: false, eightDReceived: false
    } as NonConformityResponse;

    // Personne ne peut classer a sa place un constat qu'il n'a pas vu, et
    // l'exiger bloquerait toute correction de statut ou de lot sur
    // l'historique -- en poussant a cocher au hasard pour enregistrer.
    const edit = new SuppliersNcDialogComponent(
      TestBed.inject(FormBuilder), svc, CATALOGUE as never, snack, ref,
      { supplierId: 's-1', nc: ancien });

    edit.form.patchValue({
      detectedOn: '2026-02-01', severity: 'MINOR', partNumber: 'PN-1', partQuantity: 3
    });

    expect(edit.form.controls.category.hasError('required')).toBeFalse();
    expect(edit.form.valid).toBeTrue();
  });

  it('exige le classement d\'un écart qui le porte déjà', () => {
    const classe7 = {
      id: 'snc-8', supplierId: 's-1', status: 'OPEN', detectedOn: '2026-11-02',
      severity: 'MAJOR', partNumber: 'PN-2', partQuantity: 1,
      category: 'PRODUCT' as const, natureCode: 'PRD-DIM',
      eightDRequested: false, eightDReceived: false
    } as NonConformityResponse;

    const edit = new SuppliersNcDialogComponent(
      TestBed.inject(FormBuilder), svc, CATALOGUE as never, snack, ref,
      { supplierId: 's-1', nc: classe7 });

    // Un ecart deja classe ne se declasse pas : effacer sa nature le rendrait
    // invisible au rapprochement, en silence.
    edit.form.patchValue({ natureCode: '' });
    expect(edit.form.controls.natureCode.hasError('required')).toBeTrue();
  });
});
