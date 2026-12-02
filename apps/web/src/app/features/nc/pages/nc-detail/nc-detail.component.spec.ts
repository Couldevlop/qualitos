import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { MatNativeDateModule } from '@angular/material/core';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { BehaviorSubject, Subject, of, throwError } from 'rxjs';

import { HttpErrorResponse } from '@angular/common/http';

import { SharedModule } from '../../../../shared/shared.module';
import { DirectoryService } from '../../../../core/directory/directory.service';
import { UserPickerModule } from '../../../../shared/user-picker/user-picker.module';
import { FiveWhysSharedModule } from '../../../five-whys/five-whys-shared.module';
import { IshikawaSharedModule } from '../../../ishikawa/ishikawa-shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { AuthService } from '../../../../core/auth/auth.service';
import { ConnectivityService } from '../../../../core/offline/connectivity.service';
import { FiveWhysService } from '../../../five-whys/five-whys.service';
import { FiveWhysAnalysis } from '../../../five-whys/five-whys.types';
import { IshikawaService } from '../../../ishikawa/ishikawa.service';
import { IshikawaDiagramResponse } from '../../../ishikawa/ishikawa.types';
import { NcService } from '../../nc.service';
import { CapaService } from '../../../capa/capa.service';
import { ProductsService } from '../../../products/products.service';
import { NcPhoto, NcResponse, NcStatus, VisionAnalysis } from '../../nc.types';
import { NcDetailComponent, TYPES_DE_PIECE_ACCEPTES } from './nc-detail.component';
import {
  CapaActionsDialogComponent
} from '../../../capa/pages/capa-actions-dialog/capa-actions-dialog.component';
import {
  CapaCreateDialogComponent, CapaCreateDialogData
} from '../../../capa/pages/capa-create-dialog/capa-create-dialog.component';
import { AuthzService } from '../../../../core/authz/authz.service';
import {
  NcCauseAnalysisStubModule
} from '../../components/nc-cause-analysis/testing/nc-cause-analysis.stub';
import {
  CapaActionPanelStubComponent, CapaActionPanelStubModule
} from '../../../capa/components/capa-action-panel/testing/capa-action-panel.stub';
import { CapaEvidencePanelStubModule } from '../../../capa/components/capa-evidence-panel/testing/capa-evidence-panel.stub';

/**
 * Un annuaire muet : ces bancs ne portent pas sur le choix des personnes, et
 * un sélecteur sans annuaire doit rester inoffensif.
 */
const ANNUAIRE_MUET = {
  search: () => of({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }),
  getByAccount: () => throwError(() => ({ status: 404 }))
};

function buildFiveWhys(overrides: Partial<FiveWhysAnalysis> = {}): FiveWhysAnalysis {
  return {
    id: 'fw-1', ncId: 'nc-1', ncReference: 'NC-2026-1001',
    problem: 'Étiquetage manquant', rootCause: null, steps: [],
    createdAt: '2026-08-06T10:00:00Z', updatedAt: '2026-08-06T10:00:00Z', ...overrides
  };
}

/** Aucune analyse ouverte : le cas par défaut des harnais existants. */
function fiveWhysSpy(existing: FiveWhysAnalysis[] = []): jasmine.SpyObj<FiveWhysService> {
  const spy = jasmine.createSpyObj<FiveWhysService>('FiveWhysService', ['listForNc', 'create']);
  spy.listForNc.and.returnValue(of(existing));
  return spy;
}

function ishikawaSpy(existing: IshikawaDiagramResponse[] = []): jasmine.SpyObj<IshikawaService> {
  const spy = jasmine.createSpyObj<IshikawaService>('IshikawaService', ['listForNc', 'createDiagram']);
  spy.listForNc.and.returnValue(of(existing));
  return spy;
}

function buildDiagram(id = 'ish-1'): IshikawaDiagramResponse {
  return {
    id, tenantId: 't', problemStatement: 'Étiquetage manquant', mode: 'SIX_M',
    status: 'DRAFT', ownerId: 'u1', ncId: 'nc-1',
    createdAt: '2026-06-06T00:00:00Z', updatedAt: '2026-06-06T00:00:00Z', causes: []
  };
}

function buildNc(overrides: Partial<NcResponse> = {}): NcResponse {
  return {
    id: 'nc-1', reference: 'NC-2026-1001', title: 'Étiquetage manquant',
    category: 'PROCESS', severity: 'MAJOR', status: 'OPEN', origin: 'INTERNAL',
    detectedAt: '2026-06-06T00:00:00Z', createdAt: '2026-06-06T00:00:00Z',
    updatedAt: '2026-06-06T00:00:00Z', ...overrides
  };
}

const PHOTO: NcPhoto = {
  id: 'p1', url: 'https://store/presigned/p1', contentType: 'image/jpeg',
  sizeBytes: 1234, originalFilename: 'champ.jpg', createdAt: '2026-06-06T00:00:00Z'
};

class FakeConnectivity {
  readonly online$ = new BehaviorSubject<boolean>(true);
  isOnline(): boolean { return this.online$.value; }
}

describe('NcDetailComponent — section photos', () => {
  let fixture: ComponentFixture<NcDetailComponent>;
  let component: NcDetailComponent;
  let svc: jasmine.SpyObj<NcService>;
  let connectivity: FakeConnectivity;

  function setup(nc: NcResponse, photos: NcPhoto[] = []): void {
    svc.getNc.and.returnValue(of(nc));
    svc.listPhotos.and.returnValue(of(photos));
    fixture = TestBed.createComponent(NcDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();        // ngOnInit : crée nc$ + premier reload$.next()
    // reload$ est un Subject : l'async pipe ne s'abonne qu'au CD suivant ;
    // on ré-émet pour que la vue reçoive la NC (parité avec le flux réel asynchrone).
    (component as unknown as { reload$: { next(v: void): void } }).reload$.next();
    fixture.detectChanges();
  }

  beforeEach(async () => {
    svc = jasmine.createSpyObj<NcService>('NcService', [
      'getEightDReport', 
      'getNc', 'listPhotos', 'uploadPhoto', 'deletePhoto', 'analyzePhotoVision', 'subcategories'
    ]);
    svc.subcategories.and.returnValue(of({ entries: [], defaults: true }));
    // Le D8 lit le rapport 8D pour n'en tirer que les remerciements : un
    // rapport vide suffit ici, la discipline n'est pas le sujet de ces bancs.
    svc.getEightDReport.and.returnValue(of({} as any));
    connectivity = new FakeConnectivity();

    await TestBed.configureTestingModule({
      declarations: [NcDetailComponent],
      imports: [SharedModule, UiModule, UserPickerModule, FiveWhysSharedModule,
                IshikawaSharedModule, NoopAnimationsModule, MatDatepickerModule, MatNativeDateModule,
                CapaActionPanelStubModule, CapaEvidencePanelStubModule, NcCauseAnalysisStubModule],
      providers: [
        { provide: DirectoryService, useValue: ANNUAIRE_MUET },
        // Tous les droits : ces bancs testent l'écran, pas la matrice (ADR 0078).
        { provide: AuthzService, useValue: { can: () => of(true) } },
        { provide: NcService, useValue: svc },
        { provide: ConnectivityService, useValue: connectivity },
        { provide: AuthService, useValue: { snapshot: () => ({ userId: 'u1' }) } },
        { provide: FiveWhysService, useValue: fiveWhysSpy() },
        { provide: IshikawaService, useValue: ishikawaSpy() },
        { provide: CapaService, useValue: { updateCase: () => of({}) } },
        { provide: ProductsService, useValue: { list: () => of([]) } },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ id: 'nc-1' }) } }
        }
      ]
    }).compileComponents();
  });

  it('rend une vignette par photo (img présignée + lien plein écran)', () => {
    setup(buildNc(), [PHOTO]);
    const el: HTMLElement = fixture.nativeElement;
    const imgs = el.querySelectorAll('.photo-thumb img');
    expect(imgs.length).toBe(1);
    expect((imgs[0] as HTMLImageElement).getAttribute('src')).toBe(PHOTO.url!);
    const link = el.querySelector('.photo-thumb a') as HTMLAnchorElement;
    expect(link.getAttribute('target')).toBe('_blank');
    expect(link.getAttribute('rel')).toContain('noopener');
  });

  it('affiche l’état vide quand il n’y a aucune photo', () => {
    setup(buildNc(), []);
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.photos-empty')).toBeTruthy();
    expect(el.querySelector('.photo-thumb')).toBeNull();
  });

  it('affiche le bouton d’ajout pour une NC ouverte', () => {
    setup(buildNc({ status: 'OPEN' }), []);
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.add-photo-btn')).toBeTruthy();
  });

  it('masque le bouton d’ajout quand la NC est CLOSED', () => {
    setup(buildNc({ status: 'CLOSED', origin: 'INTERNAL', closedAt: '2026-06-06T00:00:00Z' }), []);
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.add-photo-btn')).toBeNull();
  });

  it('masque le bouton d’ajout quand la NC est CANCELLED', () => {
    setup(buildNc({ status: 'CANCELLED' }), []);
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.add-photo-btn')).toBeNull();
  });

  it('affiche le message storage-disabled sur 503 (au lieu d’une erreur brute)', () => {
    svc.getNc.and.returnValue(of(buildNc()));
    svc.listPhotos.and.returnValue(throwError(() =>
      new HttpErrorResponse({ status: 503, error: { type: 'https://qualitos.io/errors/storage-disabled' } })));
    fixture = TestBed.createComponent(NcDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    (component as unknown as { reload$: { next(v: void): void } }).reload$.next();
    fixture.detectChanges();

    const el: HTMLElement = fixture.nativeElement;
    expect(component.storageDisabled$.value).toBeTrue();
    expect(el.querySelector('.storage-disabled')).toBeTruthy();
    expect(el.querySelector('.add-photo-btn')?.hasAttribute('disabled')).toBeTrue();
  });

  it('désactive le bouton d’ajout hors-ligne', () => {
    setup(buildNc(), []);
    connectivity.online$.next(false);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    const btn = el.querySelector('.add-photo-btn') as HTMLButtonElement;
    expect(btn.disabled).toBeTrue();
    expect(el.querySelector('.photos-offline-note')).toBeTruthy();
  });

  it('canAddPhoto est vrai hors état terminal, faux sinon', () => {
    setup(buildNc(), []);
    expect(component.canAddPhoto('OPEN')).toBeTrue();
    expect(component.canAddPhoto('RESOLVED')).toBeTrue();
    expect(component.canAddPhoto('CLOSED')).toBeFalse();
    expect(component.canAddPhoto('CANCELLED')).toBeFalse();
  });

  it('uploadPhoto réussi ajoute la vignette en tête', () => {
    setup(buildNc(), []);
    const newPhoto: NcPhoto = { ...PHOTO, id: 'p2', url: 'https://store/p2' };
    svc.uploadPhoto.and.returnValue(of(newPhoto));
    const file = new File([new Uint8Array([1])], 'x.png', { type: 'image/png' });
    component.onFileSelected({ target: { files: [file], value: '' } } as unknown as Event);
    fixture.detectChanges();
    expect(svc.uploadPhoto).toHaveBeenCalledWith('nc-1', file);
    expect(component.photos$.value[0].id).toBe('p2');
  });

  it('upload renvoyant 503 storage-disabled bascule l’UI sans snackbar d’erreur brute', () => {
    setup(buildNc(), []);
    const snack = TestBed.inject(MatSnackBar);
    const snackSpy = spyOn(snack, 'open');
    svc.uploadPhoto.and.returnValue(throwError(() =>
      new HttpErrorResponse({ status: 503, error: { type: 'https://qualitos.io/errors/storage-disabled' } })));
    const file = new File([new Uint8Array([1])], 'x.png', { type: 'image/png' });
    component.onFileSelected({ target: { files: [file], value: '' } } as unknown as Event);
    expect(component.storageDisabled$.value).toBeTrue();
    expect(snackSpy).not.toHaveBeenCalled();
  });

  it('deletePhoto confirme puis appelle le service et retire la vignette', () => {
    setup(buildNc(), [PHOTO]);
    const dialog = TestBed.inject(MatDialog);
    spyOn(dialog, 'open').and.returnValue({ afterClosed: () => of(true) } as never);
    svc.deletePhoto.and.returnValue(of(void 0));
    component.deletePhoto(PHOTO);
    expect(svc.deletePhoto).toHaveBeenCalledWith('nc-1', 'p1');
    expect(component.photos$.value.length).toBe(0);
  });

  it('deletePhoto annulé (confirm=false) n’appelle pas le service', () => {
    setup(buildNc(), [PHOTO]);
    const dialog = TestBed.inject(MatDialog);
    spyOn(dialog, 'open').and.returnValue({ afterClosed: () => of(false) } as never);
    component.deletePhoto(PHOTO);
    expect(svc.deletePhoto).not.toHaveBeenCalled();
    expect(component.photos$.value.length).toBe(1);
  });

  // --- analyse Vision 5S par IA ---------------------------------------------

  const VISION: VisionAnalysis = {
    imageSha256: 'abc', width: 1280, height: 720,
    score: { seiri: 70, seiton: 85, seiso: 55, seiketsu: 90, shitsuke: 65, overall: 73 },
    findings: [
      { pillar: 'SEIRI', description: 'Encombrement zone passage', severity: 'HIGH', confidence: 0.91, bbox: [1, 2, 3, 4] },
      { pillar: 'SEISO', description: 'Salissure au sol', severity: 'MEDIUM', confidence: 0.6, bbox: null }
    ]
  };

  function vfile(): File {
    return new File([new Uint8Array([1])], 'zone.png', { type: 'image/png' });
  }

  it('affiche l’invite initiale tant qu’aucune analyse n’a tourné', () => {
    setup(buildNc(), []);
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.vision-block')).toBeTruthy();
    expect(el.querySelector('.vision-scores')).toBeNull();
  });

  it('analyse réussie : rend le score 5S (5 piliers + global) et les findings', () => {
    setup(buildNc(), []);
    svc.analyzePhotoVision.and.returnValue(of(VISION));
    component.onVisionFileSelected({ target: { files: [vfile()], value: '' } } as unknown as Event);
    fixture.detectChanges();

    expect(svc.analyzePhotoVision).toHaveBeenCalled();
    const el: HTMLElement = fixture.nativeElement;
    // score global
    expect(el.querySelector('.score-overall-value')?.textContent?.trim()).toBe('73');
    // 5 barres de piliers
    expect(el.querySelectorAll('.score-bars li').length).toBe(5);
    // 2 findings
    const findings = el.querySelectorAll('.finding');
    expect(findings.length).toBe(2);
    expect(findings[0].querySelector('.finding-pillar')?.textContent?.trim()).toBe('SEIRI');
    expect(findings[0].querySelector('.finding-conf')?.textContent?.trim()).toBe('91%');
  });

  it('503 vision-unavailable : état doux dédié, pas de snackbar brute', () => {
    setup(buildNc(), []);
    const snack = TestBed.inject(MatSnackBar);
    const snackSpy = spyOn(snack, 'open');
    svc.analyzePhotoVision.and.returnValue(throwError(() =>
      new HttpErrorResponse({ status: 503, error: { type: 'https://qualitos.io/errors/vision-unavailable' } })));
    component.onVisionFileSelected({ target: { files: [vfile()], value: '' } } as unknown as Event);
    fixture.detectChanges();

    expect(component.visionUnavailable$.value).toBeTrue();
    expect(snackSpy).not.toHaveBeenCalled();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.vision-unavailable')).toBeTruthy();
    expect((el.querySelector('.analyze-btn') as HTMLButtonElement).disabled).toBeTrue();
  });

  it('413 : snackbar d’erreur, pas d’état unavailable', () => {
    setup(buildNc(), []);
    const snack = TestBed.inject(MatSnackBar);
    const snackSpy = spyOn(snack, 'open');
    svc.analyzePhotoVision.and.returnValue(throwError(() =>
      new HttpErrorResponse({ status: 413 })));
    component.onVisionFileSelected({ target: { files: [vfile()], value: '' } } as unknown as Event);
    expect(component.visionUnavailable$.value).toBeFalse();
    expect(snackSpy).toHaveBeenCalled();
  });

  it('désactive le bouton d’analyse hors-ligne', () => {
    setup(buildNc(), []);
    connectivity.online$.next(false);
    fixture.detectChanges();
    const el: HTMLElement = fixture.nativeElement;
    expect((el.querySelector('.analyze-btn') as HTMLButtonElement).disabled).toBeTrue();
    expect(el.querySelector('.vision-offline-note')).toBeTruthy();
  });

  it('clearVision efface le résultat affiché', () => {
    setup(buildNc(), []);
    svc.analyzePhotoVision.and.returnValue(of(VISION));
    component.onVisionFileSelected({ target: { files: [vfile()], value: '' } } as unknown as Event);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.vision-scores')).toBeTruthy();
    component.clearVision();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.vision-scores')).toBeNull();
  });

  it('visionScoreClass mappe les paliers (good/warn/bad)', () => {
    setup(buildNc(), []);
    expect(component.visionScoreClass(85)).toBe('score-good');
    expect(component.visionScoreClass(70)).toBe('score-warn');
    expect(component.visionScoreClass(40)).toBe('score-bad');
  });

  it('visionConfidencePct arrondit la confiance du modèle en pourcentage', () => {
    setup(buildNc(), []);
    expect(component.visionConfidencePct(0.914)).toBe(91);
    expect(component.visionConfidencePct(0.915)).toBe(92);
    expect(component.visionConfidencePct(1)).toBe(100);
  });

  it('visionSeverityClass reste défini même si le backend renvoie une sévérité vide', () => {
    setup(buildNc(), []);
    expect(component.visionSeverityClass('HIGH')).toBe('vsev vsev-high');
    expect(component.visionSeverityClass('')).toBe('vsev vsev-unknown');
  });

  it('un échec de photos non lié au stockage laisse la fiche utilisable', () => {
    svc.getNc.and.returnValue(of(buildNc()));
    svc.listPhotos.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    fixture = TestBed.createComponent(NcDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();

    expect(component.storageDisabled$.value).toBeFalse();
    expect(component.photos$.value).toEqual([]);
    expect(fixture.nativeElement.querySelector('.storage-disabled')).toBeNull();
  });

  it('ne téléverse rien quand la sélection de fichier est annulée', () => {
    setup(buildNc(), []);
    component.onFileSelected({ target: { files: null, value: 'x' } } as unknown as Event);
    expect(svc.uploadPhoto).not.toHaveBeenCalled();
  });

  it('n\'ouvre pas le sélecteur de fichier pendant un téléversement', () => {
    setup(buildNc(), []);
    const input = { click: jasmine.createSpy('click') } as unknown as HTMLInputElement;
    component.uploading$.next(true);
    component.triggerFilePicker(input);
    expect(input.click).not.toHaveBeenCalled();

    component.uploading$.next(false);
    component.triggerFilePicker(input);
    expect(input.click).toHaveBeenCalled();
  });

  it('n\'ouvre pas le sélecteur d\'analyse pendant une inférence', () => {
    setup(buildNc(), []);
    const input = { click: jasmine.createSpy('click') } as unknown as HTMLInputElement;
    component.visionAnalyzing$.next(true);
    component.triggerVisionPicker(input);
    expect(input.click).not.toHaveBeenCalled();
  });

  it('ne lance aucune analyse quand la sélection d\'image est annulée', () => {
    setup(buildNc(), []);
    component.onVisionFileSelected({ target: { files: [], value: 'x' } } as unknown as Event);
    expect(svc.analyzePhotoVision).not.toHaveBeenCalled();
  });

  it('explique un refus de fichier (413/400) et un ajout sur NC clôturée (409)', () => {
    setup(buildNc(), []);
    const snackSpy = spyOn(TestBed.inject(MatSnackBar), 'open');
    const file = new File([new Uint8Array([1])], 'x.png', { type: 'image/png' });

    svc.uploadPhoto.and.returnValue(throwError(() => new HttpErrorResponse({ status: 413 })));
    component.onFileSelected({ target: { files: [file], value: '' } } as unknown as Event);
    expect(snackSpy.calls.mostRecent().args[0]).toContain('10 Mo maximum');

    svc.uploadPhoto.and.returnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    component.onFileSelected({ target: { files: [file], value: '' } } as unknown as Event);
    expect(snackSpy.calls.mostRecent().args[0]).toContain('clôturée ou annulée');
    expect(component.uploading$.value).toBeFalse();
  });

  it('ne lance pas deux suppressions de photo en parallèle', () => {
    setup(buildNc(), [PHOTO]);
    const dialog = TestBed.inject(MatDialog);
    const openSpy = spyOn(dialog, 'open');
    component.deletingId$.next('p1');
    component.deletePhoto(PHOTO);
    expect(openSpy).not.toHaveBeenCalled();
  });

  it('signale l\'échec de suppression sans retirer la vignette', () => {
    setup(buildNc(), [PHOTO]);
    const snackSpy = spyOn(TestBed.inject(MatSnackBar), 'open');
    spyOn(TestBed.inject(MatDialog), 'open').and.returnValue({ afterClosed: () => of(true) } as never);
    svc.deletePhoto.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));

    component.deletePhoto(PHOTO);

    expect(component.photos$.value.length).toBe(1);
    expect(component.deletingId$.value).toBeNull();
    expect(snackSpy).toHaveBeenCalledWith(
      'Erreur serveur — réessayez dans un instant.', 'OK', { duration: 4000 });
  });
});

/**
 * Le workflow NC (§4.3) n'autorise qu'une transition par état : ces gardes
 * évitent d'exposer une action que le serveur refuserait, et empêchent le
 * double envoi d'une transition déjà en vol.
 */
describe('NcDetailComponent — workflow et escalade CAPA', () => {
  let fixture: ComponentFixture<NcDetailComponent>;
  let component: NcDetailComponent;
  let svc: jasmine.SpyObj<NcService>;
  let router: Router;
  let routeId: string;
  let currentUser: { userId: string } | null;

  const UUID = '22222222-2222-2222-2222-222222222222';

  function setup(nc: NcResponse = buildNc()): void {
    svc.getNc.and.returnValue(of(nc));
    fixture = TestBed.createComponent(NcDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    svc.getNc.calls.reset();   // les rechargements se comptent à partir d'ici
  }

  function confirmWith(answer: boolean): jasmine.Spy {
    return spyOn(TestBed.inject(MatDialog), 'open')
      .and.returnValue({ afterClosed: () => of(answer) } as never);
  }

  /**
   * La fenêtre de clôture répond les deux décisions qu'on lui dicte.
   *
   * <p>`undefined` = on renonce. La fenêtre a son propre banc : ici on ne
   * mesure que le BRANCHEMENT — la fiche l'ouvre-t-elle, et passe-t-elle sa
   * réponse au serveur ?
   */
  function clotureRepond(reponse: { pfmeaImpacted: boolean; controlPlanImpacted: boolean }
                         | undefined): jasmine.Spy {
    return spyOn(TestBed.inject(MatDialog), 'open')
      .and.returnValue({ afterClosed: () => of(reponse) } as never);
  }

  beforeEach(async () => {
    routeId = UUID;
    currentUser = { userId: 'u1' };
    svc = jasmine.createSpyObj<NcService>('NcService', [
      'getEightDReport', 
      'getNc', 'listPhotos', 'startAnalysis', 'defineAction', 'resolve', 'close', 'cancel',
      'escalateToCapa', 'uploadPhoto', 'deletePhoto', 'analyzePhotoVision', 'subcategories'
    ]);
    svc.subcategories.and.returnValue(of({ entries: [], defaults: true }));
    // Le D8 lit le rapport 8D pour n'en tirer que les remerciements : un
    // rapport vide suffit ici, la discipline n'est pas le sujet de ces bancs.
    svc.getEightDReport.and.returnValue(of({} as any));
    svc.listPhotos.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      declarations: [NcDetailComponent],
      imports: [SharedModule, UiModule, UserPickerModule, FiveWhysSharedModule,
                IshikawaSharedModule, NoopAnimationsModule, MatDatepickerModule, MatNativeDateModule,
                CapaActionPanelStubModule, CapaEvidencePanelStubModule, NcCauseAnalysisStubModule],
      providers: [
        { provide: DirectoryService, useValue: ANNUAIRE_MUET },
        // Tous les droits : ces bancs testent l'écran, pas la matrice (ADR 0078).
        { provide: AuthzService, useValue: { can: () => of(true) } },
        { provide: NcService, useValue: svc },
        { provide: ConnectivityService, useValue: new FakeConnectivity() },
        { provide: AuthService, useValue: { snapshot: () => currentUser } },
        { provide: FiveWhysService, useValue: fiveWhysSpy() },
        { provide: IshikawaService, useValue: ishikawaSpy() },
        { provide: CapaService, useValue: { updateCase: () => of({}) } },
        { provide: ProductsService, useValue: { list: () => of([]) } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => routeId } } } }
      ]
    }).compileComponents();

    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
  });

  it('refuse un identifiant malformé et renvoie vers la liste sans appeler l\'API', () => {
    routeId = 'nc-1/../../secrets';
    const snackSpy = spyOn(TestBed.inject(MatSnackBar), 'open');
    fixture = TestBed.createComponent(NcDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();

    expect(svc.getNc).not.toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/nc']);
    expect(snackSpy).toHaveBeenCalled();
  });

  it('accepte un identifiant de démonstration nc-… pour rester utilisable sans backend', () => {
    routeId = 'nc-42';
    svc.getNc.and.returnValue(of(buildNc({ id: 'nc-42' })));
    fixture = TestBed.createComponent(NcDetailComponent);
    fixture.detectChanges();

    expect(svc.getNc).toHaveBeenCalledWith('nc-42');
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('démarre l\'analyse, confirme et recharge la fiche', () => {
    setup();
    const snackSpy = spyOn(TestBed.inject(MatSnackBar), 'open');
    svc.startAnalysis.and.returnValue(of(buildNc({ status: 'UNDER_ANALYSIS' })));

    component.startAnalysis();

    expect(svc.startAnalysis).toHaveBeenCalledWith(UUID);
    expect(snackSpy).toHaveBeenCalled();
    expect(svc.getNc).toHaveBeenCalledTimes(1);
    expect(component.acting$.value).toBeFalse();
  });

  it('route chaque action vers sa transition serveur', () => {
    setup();
    clotureRepond({ pfmeaImpacted: false, controlPlanImpacted: false });
    svc.close.and.returnValue(of(buildNc({ status: 'CLOSED' })));
    component.close(buildNc({ status: 'RESOLVED' }));
    expect(svc.close).toHaveBeenCalledWith(
      UUID, { pfmeaImpacted: false, controlPlanImpacted: false });
  });

  /**
   * CLORE PASSE PAR LA QUESTION, et la réponse voyage jusqu'au serveur.
   *
   * <p>Un écart traité enseigne quelque chose à l'analyse des risques du
   * produit, et l'IATF 16949 en fait une exigence. La clôture ne demandait
   * rien : l'écart se refermait sans que personne n'ait eu à se prononcer, et
   * le PFMEA restait muet sur un défaut survenu pour de bon.
   */
  it('porte au serveur ce que la fenêtre a tranché', () => {
    setup();
    clotureRepond({ pfmeaImpacted: true, controlPlanImpacted: false });
    svc.close.and.returnValue(of(buildNc({ status: 'CLOSED' })));

    component.close(buildNc({ status: 'RESOLVED' }));

    expect(svc.close).toHaveBeenCalledWith(
      UUID, { pfmeaImpacted: true, controlPlanImpacted: false });
  });

  /** Renoncer à la fenêtre ne clôt rien : on n'a rien tranché. */
  it('ne clôt rien si l’on renonce à la question', () => {
    setup();
    clotureRepond(undefined);

    component.close(buildNc({ status: 'RESOLVED' }));

    expect(svc.close).not.toHaveBeenCalled();
  });

  /**
   * LES RÉPONSES DÉJÀ DONNÉES SONT REPASSÉES À LA FENÊTRE : une clôture retenue
   * par le verrou qu'elles ont posé n'a pas à les redemander.
   */
  it('repasse à la fenêtre ce que la fiche porte déjà', () => {
    setup();
    const ouvre = clotureRepond(undefined);

    component.close(buildNc({
      status: 'RESOLVED', pfmeaImpacted: true, controlPlanImpacted: false
    }));

    expect(ouvre.calls.mostRecent().args[1]).toEqual(jasmine.objectContaining({
      data: jasmine.objectContaining({ pfmeaImpacted: true, controlPlanImpacted: false })
    }));
  });

  /**
   * UN REFUS QUI S'EXPLIQUE SE LIT, et la fiche se relit derrière.
   *
   * <p>Le serveur énumère ses motifs : « le PFMEA attend sa révision » dit quoi
   * faire, là où un 409 nu se traduisait par « rechargez la page » — un conseil
   * faux, puisque recharger ne révise rien. La fiche relue porte ensuite le même
   * motif dans son bandeau, sans quoi le bouton resterait allumé au-dessus d'un
   * verrou qu'on vient d'annoncer.
   */
  it('affiche les motifs que le serveur énumère, et relit la fiche', () => {
    setup();
    const snackSpy = spyOn(TestBed.inject(MatSnackBar), 'open');
    clotureRepond({ pfmeaImpacted: true, controlPlanImpacted: false });
    svc.close.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409,
      error: {
        detail: 'IllegalStateException: risk analysis not revised',
        userMessage: 'La clôture attend la révision de 1 document(s).',
        reasons: ['Le PFMEA du produit attend sa révision pour cet écart.']
      }
    })));

    component.close(buildNc({ status: 'RESOLVED' }));

    expect(snackSpy).toHaveBeenCalledWith(
      'Le PFMEA du produit attend sa révision pour cet écart.', 'OK', { duration: 6000 });
    expect(svc.getNc).toHaveBeenCalled();
  });

  it('ignore une seconde transition tant que la première est en vol', () => {
    setup();
    svc.startAnalysis.and.returnValue(new Subject<NcResponse>());

    component.startAnalysis();
    component.startAnalysis();

    expect(svc.startAnalysis).toHaveBeenCalledTimes(1);
    expect(component.acting$.value).toBeTrue();
  });

  it('signale un refus de transition sans recharger ni exposer le détail serveur', () => {
    setup();
    const snackSpy = spyOn(TestBed.inject(MatSnackBar), 'open');
    svc.close.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { detail: 'IllegalStateException: NC not RESOLVED' }
    })));

    clotureRepond({ pfmeaImpacted: false, controlPlanImpacted: false });
    component.close(buildNc({ status: 'RESOLVED' }));

    expect(snackSpy).toHaveBeenCalledWith(
      'État incompatible — rechargez la page.', 'OK', { duration: 4000 });
    expect(svc.getNc).not.toHaveBeenCalled();
    expect(component.acting$.value).toBeFalse();
  });

  it('demande confirmation avant d\'annuler la non-conformité', () => {
    setup();
    confirmWith(true);
    svc.cancel.and.returnValue(of(buildNc({ status: 'CANCELLED' })));

    component.cancel();

    expect(svc.cancel).toHaveBeenCalledWith(UUID);
    expect(svc.getNc).toHaveBeenCalledTimes(1);
  });

  it('n\'annule rien quand la confirmation est refusée', () => {
    setup();
    confirmWith(false);
    component.cancel();
    expect(svc.cancel).not.toHaveBeenCalled();
  });

  // « Créer une CAPA » ouvre LA fenêtre commune (ADR 0088), source verrouillée
  // sur la NC : le dossier, son action unique et le lien partent d'une écriture.

  const DEMANDE = {
    title: 'Bavure', type: 'CORRECTIVE' as const, criticity: 'HIGH' as const,
    ownerId: 'kc-1', ownerName: 'a@b.c', dueDate: '2099-01-01'
  };

  /** La doublure de la fenêtre rejoue la validation par la route fournie, ou se ferme sans rien. */
  function fenetre(demande: typeof DEMANDE | undefined): jasmine.Spy {
    return spyOn(TestBed.inject(MatDialog), 'open').and.callFake(
      ((_c: unknown, config: { data: CapaCreateDialogData }) => ({
        afterClosed: () => (demande ? config.data.open!(demande) : of(undefined))
      })) as never);
  }

  it('ouvre la fenêtre commune, source verrouillée sur la NC, criticité tirée de la gravité', () => {
    setup();
    svc.escalateToCapa.and.returnValue(of(buildNc({ capaCaseId: 'capa-9' })));
    const openSpy = fenetre(DEMANDE);

    component.openCapa(buildNc({ id: UUID, reference: 'NC-2026-1001', title: 'Bavure', severity: 'CRITICAL',
      capaCaseId: undefined }));

    expect(openSpy.calls.mostRecent().args[0]).toBe(CapaCreateDialogComponent);
    const data = openSpy.calls.mostRecent().args[1]!.data as CapaCreateDialogData;
    expect(data.source).toEqual({ type: 'NON_CONFORMITY', reference: 'NC-2026-1001' });
    // Le type et la criticite sont des DONNEES, deduites de l'ecart : les
    // retaper serait du recopiage. Le titre et la description, non : recopier le
    // constat donnait un dossier qui redisait le probleme au lieu de nommer ce
    // qu'on va faire, et le champ pre-rempli se validait tel quel.
    expect(data.prefill).toEqual(jasmine.objectContaining({ type: 'CORRECTIVE', criticity: 'CRITICAL' }));
    expect(data.prefill!.title).toBeUndefined();
    expect(data.prefill!.description).toBeUndefined();
    // Le dossier part par la route de la NC, qui le rattache.
    expect(svc.escalateToCapa).toHaveBeenCalledWith(UUID, DEMANDE);
    expect(svc.getNc).toHaveBeenCalledTimes(1);
  });

  // « Définir action » ne faisait que franchir une étape du cycle de vie :
  // l'écart passait à « action définie » sans qu'aucune action n'existe nulle
  // part. Définir l'action, c'est l'écrire — et il y en a plusieurs (ADR 0115).

  it("« Ajouter des actions » ouvre la fenêtre de création quand il n'y a pas de dossier", () => {
    setup();
    svc.escalateToCapa.and.returnValue(of(buildNc({ capaCaseId: 'capa-9' })));
    const openSpy = fenetre(DEMANDE);

    component.addActions(buildNc({ id: UUID, reference: 'NC-2026-1001', title: 'Bavure',
      severity: 'MAJOR', status: 'UNDER_ANALYSIS', capaCaseId: undefined }));

    expect(openSpy.calls.mostRecent().args[0]).toBe(CapaCreateDialogComponent);
    const data = openSpy.calls.mostRecent().args[1]!.data as CapaCreateDialogData;
    expect(data.source).toEqual({ type: 'NON_CONFORMITY', reference: 'NC-2026-1001' });
    expect(data.prefill).toEqual(jasmine.objectContaining({ criticity: 'HIGH' }));
    // C'est la route de la NC qui ouvre le dossier : elle le rattache ET fait
    // avancer l'écart, d'un seul geste côté serveur.
    expect(svc.escalateToCapa).toHaveBeenCalledWith(UUID, DEMANDE);
  });

  it("« Ajouter des actions » ne franchit plus l'étape toute seule", () => {
    setup();
    svc.escalateToCapa.and.returnValue(of(buildNc({ capaCaseId: 'capa-9' })));
    fenetre(DEMANDE);

    component.addActions(buildNc({ id: UUID, status: 'UNDER_ANALYSIS', capaCaseId: undefined }));

    expect(svc.defineAction).not.toHaveBeenCalled();
  });

  /**
   * Avec un dossier, le bouton n'y navigue plus : il ouvre la fenêtre qui liste
   * ses actions, là où l'écart se lit. Quitter la fiche pour ajouter une action
   * faisait perdre le constat, les photos et la cause de vue.
   */
  it("« Ajouter des actions » ouvre la liste des actions du dossier existant", () => {
    setup();
    const openSpy = spyOn(TestBed.inject(MatDialog), 'open')
      .and.returnValue({ afterClosed: () => of(false) } as never);

    component.addActions(buildNc({ id: UUID, reference: 'NC-2026-1001',
      status: 'ACTION_DEFINED', capaCaseId: 'capa-7' }));

    expect(openSpy.calls.mostRecent().args[0]).toBe(CapaActionsDialogComponent);
    expect(openSpy.calls.mostRecent().args[1]!.data)
      .toEqual({ capaCaseId: 'capa-7', reference: 'NC-2026-1001' });
    expect(router.navigate).not.toHaveBeenCalled();
    expect(svc.escalateToCapa).not.toHaveBeenCalled();
  });

  // Une action qui a bougé change le statut de l'écart côté serveur : la fiche
  // afficherait l'état d'avant si elle ne se relisait pas.
  it('relit la fiche quand une action a bougé dans la fenêtre', () => {
    setup();
    spyOn(TestBed.inject(MatDialog), 'open')
      .and.returnValue({ afterClosed: () => of(true) } as never);

    component.addActions(buildNc({ id: UUID, capaCaseId: 'capa-7' }));

    expect(svc.getNc).toHaveBeenCalledTimes(1);
  });

  it('ne relit pas la fiche quand la fenêtre se ferme sans rien changer', () => {
    setup();
    spyOn(TestBed.inject(MatDialog), 'open')
      .and.returnValue({ afterClosed: () => of(false) } as never);

    component.addActions(buildNc({ id: UUID, capaCaseId: 'capa-7' }));

    expect(svc.getNc).not.toHaveBeenCalled();
  });

  /**
   * Un dossier terminé s'ouvre quand même : relire ce qui reste ouvert est
   * légitime après la clôture. Sans dossier, c'est la création qui s'ouvre, et
   * la garde est celle du serveur : il ouvre le dossier quel que soit le statut
   * et ne fait avancer l'écart que s'il était en analyse. Le bouton a un temps
   * exigé « en analyse » — garde héritée de l'ancien « Définir action », qui
   * franchissait une étape du cycle de vie — et elle empêchait d'ouvrir une
   * CAPA sur un écart tout juste signalé.
   */
  it('ouvre les actions dès qu’un dossier existe, quel que soit l’état de l’écart', () => {
    setup();

    expect(component.canAddActions(buildNc({ status: 'CLOSED', capaCaseId: 'capa-7' }))).toBeTrue();
    expect(component.canAddActions(buildNc({ status: 'OPEN', capaCaseId: undefined }))).toBeTrue();
    expect(component.canAddActions(buildNc({ status: 'UNDER_ANALYSIS', capaCaseId: undefined }))).toBeTrue();
    // Termine et sans dossier : il n'y a plus rien a ouvrir.
    expect(component.canAddActions(buildNc({ status: 'CLOSED', capaCaseId: undefined }))).toBeFalse();
    expect(component.canAddActions(buildNc({ status: 'CANCELLED', capaCaseId: undefined }))).toBeFalse();
  });

  /**
   * Ouvrir une CAPA de plus est un autre geste que lire celles qui existent :
   * un ecart termine n'attend plus d'action, et en decider une la laisserait
   * bloquer une cloture deja prononcee. L'ecran 8D tient le meme critere.
   */
  it('refuse une CAPA de plus sur un ecart termine, dossier ou pas', () => {
    setup();

    expect(component.accepteUneCapaDePlus(buildNc({ status: 'OPEN' }))).toBeTrue();
    expect(component.accepteUneCapaDePlus(buildNc({ status: 'UNDER_ANALYSIS' }))).toBeTrue();
    expect(component.accepteUneCapaDePlus(buildNc({ status: 'ACTION_DEFINED' }))).toBeTrue();
    // Le dossier existant ne rouvre pas le droit d'en ouvrir un nouveau.
    expect(component.accepteUneCapaDePlus(buildNc({ status: 'CLOSED', capaCaseId: 'capa-7' }))).toBeFalse();
    expect(component.accepteUneCapaDePlus(buildNc({ status: 'CANCELLED' }))).toBeFalse();
    expect(component.accepteUneCapaDePlus(buildNc({ status: 'REJECTED' }))).toBeFalse();
  });

  it('propose la criticité selon la gravité de l\'écart', () => {
    expect(NcDetailComponent.criticityOf('MINOR')).toBe('LOW');
    expect(NcDetailComponent.criticityOf('MAJOR')).toBe('HIGH');
    expect(NcDetailComponent.criticityOf('CRITICAL')).toBe('CRITICAL');
  });

  it('ouvre la CAPA existante au lieu d\'en proposer une seconde', () => {
    setup();
    const openSpy = spyOn(TestBed.inject(MatDialog), 'open');

    component.openCapa(buildNc({ capaCaseId: 'capa-1' }));

    expect(openSpy).not.toHaveBeenCalled();
    expect(svc.escalateToCapa).not.toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/capa', 'capa-1']);
  });

  it('signale une réponse sans lien plutôt que d\'annoncer un dossier introuvable', (done) => {
    setup();
    svc.escalateToCapa.and.returnValue(of(buildNc({ capaCaseId: undefined })));
    let data: CapaCreateDialogData | undefined;
    spyOn(TestBed.inject(MatDialog), 'open').and.callFake(((_c: unknown, config: { data: CapaCreateDialogData }) => {
      data = config.data;
      return { afterClosed: () => of(undefined) };
    }) as never);

    component.openCapa(buildNc({ capaCaseId: undefined }));
    data!.open!(DEMANDE).subscribe({
      next: () => fail('pas de lien, pas de dossier annoncé'),
      error: () => done()
    });
  });

  it('ne recharge pas la fiche quand la fenêtre est refermée sans rien créer', () => {
    setup();
    fenetre(undefined);

    component.openCapa(buildNc({ capaCaseId: undefined }));

    expect(svc.escalateToCapa).not.toHaveBeenCalled();
    expect(svc.getNc).not.toHaveBeenCalled();
  });

  it('ne fait rien pendant qu\'une autre action est en vol', () => {
    setup();
    const openSpy = spyOn(TestBed.inject(MatDialog), 'open');
    component.acting$.next(true);

    component.openCapa(buildNc({ capaCaseId: undefined }));

    expect(openSpy).not.toHaveBeenCalled();
  });

  // Le lien vers le dossier a quitté l'en-tête pour la carte de l'action : on y
  // va désormais pour ce que l'en-tête ne disait pas, l'avancement.
  // La DISCIPLINE D5 existe toujours -- c'est une etape du traitement 8D. Ce
  // qui change, c'est son contenu : sans dossier, l'invite a en ouvrir un, et
  // aucun tableau d'actions.
  it('garde la discipline D5 et n’y met aucun tableau tant qu’il n’y a pas de dossier', () => {
    setup(buildNc({ capaCaseId: undefined }));
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[data-test="capa-action"]')).not.toBeNull();
    expect(el.querySelector('qos-capa-action-panel')).toBeNull();
    expect(el.querySelector('[data-test="capa-action-vide"]')).not.toBeNull();
  });

  /**
   * UN SEUL bouton d'actions dans l'en-tête. Ils étaient deux, côte à côte,
   * pour le même geste : « Ajouter des actions » et « Ajouter une CAPA »
   * ouvraient la même fenêtre de création sans dossier, et avec un dossier l'un
   * listait ses actions quand l'autre y naviguait.
   *
   * <p>Son libellé suit l'état, parce que les deux états ne promettent pas la
   * même chose : sans dossier il n'y a rien à lire, et la première action
   * s'écrit avec le dossier qui la portera ; avec, on vient voir ce qui reste.
   */
  it('ne garde qu\u2019un bouton d\u2019actions, dont le libellé suit l\u2019état', () => {
    setup(buildNc({ capaCaseId: undefined }));
    fixture.detectChanges();
    let el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[data-test="definir-action"]')).toBeNull();
    expect(el.querySelector('[data-test="creer-capa"]')!.textContent).toContain('Nouvelle action');

    setup(buildNc({ capaCaseId: '99999999-9999-9999-9999-999999999999' }));
    fixture.detectChanges();
    el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('[data-test="definir-action"]')).toBeNull();
    expect(el.querySelector('[data-test="creer-capa"]')!.textContent).toContain('Voir les actions');
  });

  it('ne montre jamais l’identifiant brut du dossier, ni de lien vers lui', () => {
    setup(buildNc({ capaCaseId: '99999999-9999-9999-9999-999999999999' }));
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    // LE LIEN EST PARTI : chaque ligne du tableau EST une CAPA (ADR 0135), et
    // proposer d'aller la voir ailleurs renvoyait au meme endroit.
    expect(el.querySelector('[data-test^="capa-dossier-"]'))
      .withContext('plus de bouton « Voir la CAPA » au-dessus du tableau')
      .toBeNull();
    // L'identifiant reste un repere de banc : il ne se LIT nulle part.
    expect(el.textContent).not.toContain('99999999-9999');
  });

  it('confie le dossier au panneau d’action, qui n’a que l’identifiant', () => {
    setup(buildNc({ capaCaseId: '99999999-9999-9999-9999-999999999999' }));
    fixture.detectChanges();
    const panneau = fixture.debugElement
      .query(By.directive(CapaActionPanelStubComponent)).componentInstance as CapaActionPanelStubComponent;
    expect(panneau.capaCaseIds).toEqual(['99999999-9999-9999-9999-999999999999']);
  });

  /**
   * UNE SEULE LIGNE PAR ACTION. Les trois tableaux portaient la colonne
   * « Nature de l'action » alors que chacun ne montre qu'une nature : le mot se
   * répétait sur toutes les lignes, et la place qu'il prenait manquait à
   * l'intitulé, qui se repliait — chaque action tenait deux lignes.
   */
  it('ne demande la colonne « Nature » à aucun des trois tableaux d’actions', () => {
    setup(buildNc({ capaCaseId: '99999999-9999-9999-9999-999999999999' }));
    fixture.detectChanges();
    const panneaux = fixture.debugElement
      .queryAll(By.directive(CapaActionPanelStubComponent))
      .map(d => d.componentInstance as CapaActionPanelStubComponent);

    expect(panneaux.length).toBe(3);
    panneaux.forEach(p => expect(p.colonneNature).toBeFalse());
  });

  /**
   * LA PREUVE SE DÉPOSE AU D6, ET LÀ SEULEMENT pour une action qui traite la
   * cause. Le D7 portait lui aussi une colonne « Preuve » : la même pièce
   * s'attachait donc à deux endroits sur un seul écran, et celui qui la
   * cherchait devait regarder les deux. Le D3 garde la sienne : un geste de
   * confinement prouve qu'IL a été fait, ce que le D6 ne démontre pas — le
   * D6 démontre que le problème a CESSÉ, ce qu'un endiguement ne prétend pas.
   */
  it('montre la colonne « Preuve » au D3 et au D7, jamais au D5', () => {
    setup(buildNc({ capaCaseId: '99999999-9999-9999-9999-999999999999' }));
    fixture.detectChanges();
    const parNature = new Map<string, CapaActionPanelStubComponent>();
    fixture.debugElement.queryAll(By.directive(CapaActionPanelStubComponent))
      .map(d => d.componentInstance as CapaActionPanelStubComponent)
      .forEach(p => parNature.set(p.natures[0], p));

    expect(parNature.get('CONTAINMENT')!.colonnePreuve).toBeTrue();
    // Une disposition préventive évite que le problème survienne AILLEURS : sa
    // preuve atteste qu'elle a été prise, non que celui-ci a cessé. Elle se
    // dépose donc sur sa ligne, comme celle d'un endiguement, et le D6 n'a
    // plus à rendre compte, sous la même rubrique, d'un effet et d'une
    // précaution.
    expect(parNature.get('PREVENTIVE')!.colonnePreuve).toBeTrue();
    expect(parNature.get('CORRECTIVE')!.colonnePreuve).toBeFalse();
  });

  // Faire avancer l'action depuis la fiche change son statut ET celui de l'écart
  // côté serveur : une fiche qui ne se relit pas afficherait l'état d'avant.
  it('relit la fiche quand le panneau annonce un changement', () => {
    setup(buildNc({ capaCaseId: '99999999-9999-9999-9999-999999999999' }));
    fixture.detectChanges();
    svc.getNc.calls.reset();
    const panneau = fixture.debugElement
      .query(By.directive(CapaActionPanelStubComponent)).componentInstance as CapaActionPanelStubComponent;

    panneau.changed.emit();

    expect(svc.getNc).toHaveBeenCalledTimes(1);
  });

  /**
   * LA RESOLUTION NE RECLAME PLUS RIEN. Une fenetre exigeait une note de
   * resolution avant chaque passage, alors que ce qui a resolu l'ecart est deja
   * ecrit, et mieux : les actions menees au D5 et au D7, les preuves de leur
   * efficacite au D6. Le banc verifie qu'AUCUNE fenetre ne s'ouvre -- sans quoi
   * remettre le dialogue passerait inapercu.
   */
  it('résout sans ouvrir de fenêtre, et recharge la fiche', () => {
    setup(buildNc({ status: 'ACTION_DEFINED' }));
    svc.getNc.calls.reset();
    svc.resolve.and.returnValue(of(buildNc({ status: 'RESOLVED' })));
    const openSpy = spyOn(TestBed.inject(MatDialog), 'open');

    component.openResolve(buildNc({ id: UUID, status: 'ACTION_DEFINED' }));

    expect(openSpy).not.toHaveBeenCalled();
    expect(svc.resolve).toHaveBeenCalledWith(UUID, {});
    expect(svc.getNc).toHaveBeenCalledTimes(1);
  });

  /**
   * Les TRANSITIONS du workflow restent exclusives : un état, un pas suivant.
   * Le bouton d'actions, lui, n'est pas une transition — il ouvre un dossier ou
   * liste ce qui reste — et il est donc offert sur les quatre états vivants.
   */
  it('n\'autorise qu\'une seule transition par état du workflow', () => {
    setup();
    const statuses: NcStatus[] =
      ['OPEN', 'UNDER_ANALYSIS', 'ACTION_DEFINED', 'RESOLVED', 'CLOSED', 'CANCELLED'];
    const transitions = statuses.map(s => [
      component.canStartAnalysis(s), component.canResolve(s), component.canClose(s)
    ].filter(Boolean).length);
    expect(transitions).toEqual([1, 0, 1, 1, 0, 0]);

    // Le bouton d'actions suit la garde du serveur : tant que l'écart vit.
    const actions = statuses.map(s => component.canAddActions(buildNc({ status: s })));
    expect(actions).toEqual([true, true, true, true, false, false]);

    expect(component.canStartAnalysis('OPEN')).toBeTrue();
    expect(component.canResolve('ACTION_DEFINED')).toBeTrue();
    expect(component.canClose('RESOLVED')).toBeTrue();
  });

  it('interdit annulation et escalade sur une NC déjà close ou annulée', () => {
    setup();
    expect(component.canCancel('OPEN')).toBeTrue();
    expect(component.canEscalate('RESOLVED')).toBeTrue();
    expect(component.canCancel('CLOSED')).toBeFalse();
    expect(component.canEscalate('CANCELLED')).toBeFalse();
  });

  it('découpe les URLs de photos saisies ligne à ligne, sans blanc ni ligne vide', () => {
    setup();
    expect(component.photoList('  https://a/1.jpg \r\n\n  https://a/2.jpg  \n'))
      .toEqual(['https://a/1.jpg', 'https://a/2.jpg']);
    expect(component.photoList('')).toEqual([]);
    expect(component.photoList(undefined)).toEqual([]);
  });

  it('dérive les classes de badge du statut et de la sévérité', () => {
    setup();
    expect(component.statusBadgeClass('ACTION_DEFINED')).toBe('badge badge-action_defined');
    expect(component.severityBadgeClass('MINOR')).toBe('sev sev-minor');
  });

  it('revient à la liste des non-conformités', () => {
    setup();
    component.goBack();
    expect(router.navigate).toHaveBeenCalledWith(['/nc']);
  });
});

/**
 * Entrée des 5 Pourquoi depuis la fiche de non-conformité.
 *
 * <p>La méthode part d'un écart constaté : sans ce point d'entrée, l'écran des
 * analyses ne pouvait rester que vide — aucun chemin ne permettait d'en ouvrir
 * une. Ce qui se teste ici, c'est qu'un même geste ouvre l'analyse existante ou
 * la crée, sans que l'utilisateur ait à savoir laquelle des deux choses arrive,
 * et qu'une NC clôturée reste relisible sans redevenir modifiable.
 */
describe('NcDetailComponent — entrée 5 Pourquoi', () => {
  let fixture: ComponentFixture<NcDetailComponent>;
  let component: NcDetailComponent;
  let svc: jasmine.SpyObj<NcService>;
  let fiveWhys: jasmine.SpyObj<FiveWhysService>;
  let ishikawa: jasmine.SpyObj<IshikawaService>;
  let router: Router;

  const UUID = '33333333-3333-3333-3333-333333333333';

  function setup(nc: NcResponse = buildNc({ id: UUID })): void {
    svc.getNc.and.returnValue(of(nc));
    fixture = TestBed.createComponent(NcDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    (component as unknown as { reload$: { next(v: void): void } }).reload$.next();
    fixture.detectChanges();
  }

  function bouton(): HTMLButtonElement | null {
    return (fixture.nativeElement as HTMLElement).querySelector('button.five-whys-btn');
  }

  async function configure(existing: FiveWhysAnalysis[]): Promise<void> {
    fiveWhys = fiveWhysSpy(existing);
    ishikawa = ishikawaSpy();
    svc = jasmine.createSpyObj<NcService>('NcService', [
      'getEightDReport', 'getNc', 'listPhotos', 'subcategories']);
    svc.listPhotos.and.returnValue(of([]));
    svc.subcategories.and.returnValue(of({ entries: [], defaults: true }));
    // Le D8 lit le rapport 8D pour n'en tirer que les remerciements : un
    // rapport vide suffit ici, la discipline n'est pas le sujet de ces bancs.
    svc.getEightDReport.and.returnValue(of({} as any));

    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      declarations: [NcDetailComponent],
      imports: [SharedModule, UiModule, UserPickerModule, FiveWhysSharedModule,
                IshikawaSharedModule, NoopAnimationsModule, MatDatepickerModule, MatNativeDateModule,
                CapaActionPanelStubModule, CapaEvidencePanelStubModule, NcCauseAnalysisStubModule],
      providers: [
        { provide: DirectoryService, useValue: ANNUAIRE_MUET },
        // Tous les droits : ces bancs testent l'écran, pas la matrice (ADR 0078).
        { provide: AuthzService, useValue: { can: () => of(true) } },
        { provide: NcService, useValue: svc },
        { provide: ConnectivityService, useValue: new FakeConnectivity() },
        { provide: AuthService, useValue: { snapshot: () => ({ userId: 'u1' }) } },
        { provide: FiveWhysService, useValue: fiveWhys },
        { provide: IshikawaService, useValue: ishikawa },
        { provide: CapaService, useValue: { updateCase: () => of({}) } },
        { provide: ProductsService, useValue: { list: () => of([]) } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: UUID }) } } }
      ]
    }).compileComponents();

    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
  }

  it('interroge les analyses ouvertes sur CETTE non-conformité', async () => {
    await configure([]);
    setup();

    expect(fiveWhys.listForNc).toHaveBeenCalledWith(UUID);
    expect(component.fiveWhys$.value).toEqual([]);
  });

  it('affiche le nombre d\'analyses déjà ouvertes', async () => {
    await configure([buildFiveWhys({ id: 'fw-1' }), buildFiveWhys({ id: 'fw-2' })]);
    setup();

    const compteur = (fixture.nativeElement as HTMLElement).querySelector('.fw-count');
    expect(compteur?.textContent?.trim()).toBe('2');
  });

  it('n\'affiche aucun compteur tant qu\'aucune analyse n\'existe', async () => {
    await configure([]);
    setup();

    expect((fixture.nativeElement as HTMLElement).querySelector('.fw-count')).toBeNull();
  });

  it('ouvre l\'analyse la plus récente sans en créer une seconde', async () => {
    // Le serveur rend les analyses de la plus récente à la plus ancienne.
    await configure([buildFiveWhys({ id: 'fw-recent' }), buildFiveWhys({ id: 'fw-ancienne' })]);
    setup();

    component.openFiveWhys();

    expect(fiveWhys.create).not.toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/five-whys', 'fw-recent']);
  });

  it('crée l\'analyse puis l\'ouvre quand il n\'y en a aucune', async () => {
    await configure([]);
    fiveWhys.create.and.returnValue(of(buildFiveWhys({ id: 'fw-neuve' })));
    setup();

    component.openFiveWhys();

    expect(fiveWhys.create).toHaveBeenCalledWith({ ncId: UUID });
    expect(router.navigate).toHaveBeenCalledWith(['/five-whys', 'fw-neuve']);
    // L'analyse créée rejoint la liste : un second clic ne doit pas en créer une autre.
    expect(component.fiveWhys$.value.map(a => a.id)).toEqual(['fw-neuve']);
  });

  it('ne crée qu\'une analyse même sur double clic', async () => {
    await configure([]);
    const pending = new Subject<FiveWhysAnalysis>();
    fiveWhys.create.and.returnValue(pending.asObservable());
    setup();

    component.openFiveWhys();
    component.openFiveWhys();

    expect(fiveWhys.create).toHaveBeenCalledTimes(1);
    pending.next(buildFiveWhys({ id: 'fw-neuve' }));
    pending.complete();
    expect(component.fiveWhysBusy$.value).toBeFalse();
  });

  it('signale un refus de création sans bloquer le bouton', async () => {
    await configure([]);
    fiveWhys.create.and.returnValue(throwError(() =>
      new HttpErrorResponse({ status: 409, error: { title: 'Invalid Non-Conformity State' } })));
    const snackSpy = spyOn(TestBed.inject(MatSnackBar), 'open');
    setup();

    component.openFiveWhys();

    expect(snackSpy).toHaveBeenCalled();
    expect(component.fiveWhysBusy$.value).toBeFalse();
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('ferme l\'entrée sur une NC clôturée sans analyse', async () => {
    await configure([]);
    setup(buildNc({ id: UUID, status: 'CLOSED' }));

    expect(component.canOpenFiveWhys('CLOSED')).toBeFalse();
    expect(bouton()?.disabled).toBeTrue();
  });

  it('laisse relire l\'analyse d\'une NC clôturée : c\'est elle qui explique la décision', async () => {
    await configure([buildFiveWhys({ id: 'fw-1', rootCause: 'Presse mal réglée' })]);
    setup(buildNc({ id: UUID, status: 'CLOSED' }));

    expect(component.canOpenFiveWhys('CLOSED')).toBeTrue();

    component.openFiveWhys();

    expect(router.navigate).toHaveBeenCalledWith(['/five-whys', 'fw-1']);
  });

  it('laisse la fiche utilisable quand la liste des analyses échoue', async () => {
    await configure([]);
    fiveWhys.listForNc.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    setup();

    expect(component.fiveWhys$.value).toEqual([]);
    expect((fixture.nativeElement as HTMLElement).querySelector('h1')).not.toBeNull();
  });
});

/**
 * L'Ishikawa se lançait d'un écran qui ne savait pas de quel écart il parlait :
 * il fallait quitter la fiche, créer le diagramme à la main et recopier l'énoncé
 * du problème. Ce qui se teste ici, c'est qu'un même geste ouvre le diagramme
 * existant ou le crée, en reprenant le contexte de la non-conformité.
 */
describe('NcDetailComponent — entrée Ishikawa', () => {
  let fixture: ComponentFixture<NcDetailComponent>;
  let component: NcDetailComponent;
  let svc: jasmine.SpyObj<NcService>;
  let ishikawa: jasmine.SpyObj<IshikawaService>;
  let router: Router;

  const UUID = '44444444-4444-4444-4444-444444444444';

  function setup(nc: NcResponse = buildNc({ id: UUID })): void {
    svc.getNc.and.returnValue(of(nc));
    fixture = TestBed.createComponent(NcDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    (component as unknown as { reload$: { next(v: void): void } }).reload$.next();
    fixture.detectChanges();
  }

  function bouton(): HTMLButtonElement | null {
    return (fixture.nativeElement as HTMLElement).querySelector('button.ishikawa-btn');
  }

  async function configure(existing: IshikawaDiagramResponse[]): Promise<void> {
    ishikawa = ishikawaSpy(existing);
    svc = jasmine.createSpyObj<NcService>('NcService', [
      'getEightDReport', 'getNc', 'listPhotos', 'subcategories']);
    svc.listPhotos.and.returnValue(of([]));
    svc.subcategories.and.returnValue(of({ entries: [], defaults: true }));
    // Le D8 lit le rapport 8D pour n'en tirer que les remerciements : un
    // rapport vide suffit ici, la discipline n'est pas le sujet de ces bancs.
    svc.getEightDReport.and.returnValue(of({} as any));

    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      declarations: [NcDetailComponent],
      imports: [SharedModule, UiModule, UserPickerModule, FiveWhysSharedModule,
                IshikawaSharedModule, NoopAnimationsModule, MatDatepickerModule, MatNativeDateModule,
                CapaActionPanelStubModule, CapaEvidencePanelStubModule, NcCauseAnalysisStubModule],
      providers: [
        { provide: DirectoryService, useValue: ANNUAIRE_MUET },
        // Tous les droits : ces bancs testent l'écran, pas la matrice (ADR 0078).
        { provide: AuthzService, useValue: { can: () => of(true) } },
        { provide: NcService, useValue: svc },
        { provide: ConnectivityService, useValue: new FakeConnectivity() },
        { provide: AuthService, useValue: { snapshot: () => ({ userId: 'u1' }) } },
        { provide: FiveWhysService, useValue: fiveWhysSpy() },
        { provide: IshikawaService, useValue: ishikawa },
        { provide: CapaService, useValue: { updateCase: () => of({}) } },
        { provide: ProductsService, useValue: { list: () => of([]) } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ id: UUID }) } } }
      ]
    }).compileComponents();

    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
  }

  it('interroge les diagrammes ouverts sur CETTE non-conformité', async () => {
    await configure([]);
    setup();

    expect(ishikawa.listForNc).toHaveBeenCalledWith(UUID);
  });

  it("le bouton s'affiche sur les deux origines de NC", async () => {
    await configure([]);
    setup(buildNc({ id: UUID, origin: 'INTERNAL' }));
    expect(bouton()).not.toBeNull();

    await configure([]);
    setup(buildNc({ id: UUID, origin: 'EXTERNAL' }));
    // L'origine ne change rien à la recherche de causes : un écart reste un écart.
    expect(bouton()).not.toBeNull();
  });

  it('crée le diagramme en reprenant le contexte, puis il ouvre le diagramme', async () => {
    await configure([]);
    ishikawa.createDiagram.and.returnValue(of(buildDiagram('ish-9')));
    setup(buildNc({ id: UUID, title: 'Étiquetage manquant', description: 'Sur le lot 42' }));

    component.openIshikawa(buildNc({ id: UUID, title: 'Étiquetage manquant', description: 'Sur le lot 42' }));

    // L'énoncé du problème vient de la NC : personne n'a à le retaper.
    expect(ishikawa.createDiagram).toHaveBeenCalledWith(jasmine.objectContaining({
      problemStatement: 'Étiquetage manquant',
      description: 'Sur le lot 42',
      ncId: UUID
    }));
    expect(router.navigate).toHaveBeenCalledWith(['/ishikawa', 'ish-9']);
  });

  it('ouvre le diagramme existant au lieu de créer un second', async () => {
    await configure([buildDiagram('ish-1')]);
    setup();

    component.openIshikawa(buildNc({ id: UUID }));

    expect(ishikawa.createDiagram).not.toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/ishikawa', 'ish-1']);
  });

  it('ferme l’entrée sur une NC clôturée sans diagramme', async () => {
    await configure([]);
    setup(buildNc({ id: UUID, status: 'CLOSED' }));

    expect(component.canOpenIshikawa('CLOSED')).toBeFalse();
    expect(bouton()?.disabled).toBeTrue();
  });

  it('laisse relire le diagramme d’une NC clôturée', async () => {
    await configure([buildDiagram('ish-1')]);
    setup(buildNc({ id: UUID, status: 'CLOSED' }));

    expect(component.canOpenIshikawa('CLOSED')).toBeTrue();
    component.openIshikawa(buildNc({ id: UUID, status: 'CLOSED' }));
    expect(router.navigate).toHaveBeenCalledWith(['/ishikawa', 'ish-1']);
  });

  it('laisse la fiche utilisable quand la liste des diagrammes échoue', async () => {
    await configure([]);
    ishikawa.listForNc.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    setup();

    expect(component.ishikawa$.value).toEqual([]);
    expect((fixture.nativeElement as HTMLElement).querySelector('h1')).not.toBeNull();
  });
});

/**
 * « Une non-conformite devient un PDCA ou un projet DMAIC selon sa gravite. »
 *
 * <p>La CAPA traite l'ecart lui-meme ; le cycle ou le projet traite ce que
 * l'ecart revele. Ce banc tient le chemin : la fenetre s'ouvre avec le contexte
 * de l'ecart, l'ecran emmene la ou le travail se fait, et un ecart deja traite
 * renvoie au dossier existant au lieu d'en proposer un second.
 */
describe('NcDetailComponent — conversion en cycle ou en projet', () => {
  let fixture: ComponentFixture<NcDetailComponent>;
  let component: NcDetailComponent;
  let svc: jasmine.SpyObj<NcService>;
  let router: Router;

  const UUID = '55555555-5555-5555-5555-555555555555';

  function setup(nc: NcResponse = buildNc({ id: UUID })): void {
    svc.getNc.and.returnValue(of(nc));
    fixture = TestBed.createComponent(NcDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  function fenetreRend(choix: unknown): jasmine.Spy {
    return spyOn(TestBed.inject(MatDialog), 'open')
      .and.returnValue({ afterClosed: () => of(choix) } as never);
  }

  beforeEach(async () => {
    svc = jasmine.createSpyObj<NcService>('NcService',
      ['getEightDReport', 'getNc', 'listPhotos', 'subcategories', 'convert']);
    svc.subcategories.and.returnValue(of({ entries: [], defaults: true }));
    // Le D8 lit le rapport 8D pour n'en tirer que les remerciements : un
    // rapport vide suffit ici, la discipline n'est pas le sujet de ces bancs.
    svc.getEightDReport.and.returnValue(of({} as any));
    svc.listPhotos.and.returnValue(of([]));

    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      declarations: [NcDetailComponent],
      imports: [SharedModule, UiModule, UserPickerModule, FiveWhysSharedModule,
                IshikawaSharedModule, NoopAnimationsModule, MatDatepickerModule, MatNativeDateModule,
                CapaActionPanelStubModule, CapaEvidencePanelStubModule, NcCauseAnalysisStubModule],
      providers: [
        { provide: DirectoryService, useValue: ANNUAIRE_MUET },
        { provide: AuthzService, useValue: { can: () => of(true) } },
        { provide: NcService, useValue: svc },
        { provide: ConnectivityService, useValue: new FakeConnectivity() },
        { provide: AuthService, useValue: { snapshot: () => ({ userId: 'u1' }) } },
        { provide: FiveWhysService, useValue: fiveWhysSpy() },
        { provide: IshikawaService, useValue: ishikawaSpy() },
        { provide: CapaService, useValue: { updateCase: () => of({}) } },
        { provide: ProductsService, useValue: { list: () => of([]) } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => UUID } } } }
      ]
    }).compileComponents();

    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
  });

  it("ouvre la fenetre avec la reference, le titre et la gravite de l'ecart", () => {
    const ouvre = fenetreRend(undefined);
    setup(buildNc({ id: UUID, reference: 'NC-2026-0007', title: 'Bavure', severity: 'CRITICAL' }));

    component.convert(buildNc({
      id: UUID, reference: 'NC-2026-0007', title: 'Bavure', severity: 'CRITICAL'
    }));

    expect(ouvre.calls.mostRecent().args[1]).toEqual(jasmine.objectContaining({
      data: { reference: 'NC-2026-0007', title: 'Bavure', severity: 'CRITICAL' }
    }));
  });

  it("n'ecrit rien quand on renonce", () => {
    fenetreRend(undefined);
    setup();

    component.convert(buildNc({ id: UUID }));

    expect(svc.convert).not.toHaveBeenCalled();
  });

  it('ouvre le cycle et emmene dessus', () => {
    fenetreRend({ method: 'PDCA', pilotId: 'u9', dueDate: null });
    svc.convert.and.returnValue(of(buildNc({ id: UUID, pdcaCycleId: 'cycle-1' })));
    setup();

    component.convert(buildNc({ id: UUID }));

    expect(svc.convert).toHaveBeenCalledWith(UUID,
      { method: 'PDCA', pilotId: 'u9', dueDate: null });
    // S'arreter sur la fiche obligerait a retrouver a la main un dossier qu'on
    // vient de creer.
    expect(router.navigate).toHaveBeenCalledWith(['/pdca', 'cycle-1']);
  });

  it('ouvre le projet et emmene dessus', () => {
    fenetreRend({ method: 'DMAIC', pilotId: 'u9', dueDate: '2027-03-01' });
    svc.convert.and.returnValue(of(buildNc({ id: UUID, dmaicProjectId: 'projet-1' })));
    setup();

    component.convert(buildNc({ id: UUID, severity: 'CRITICAL' }));

    expect(router.navigate).toHaveBeenCalledWith(['/dmaic', 'projet-1']);
  });

  it('renvoie au cycle existant sans rien ouvrir de second', () => {
    // Deux chantiers sur le meme ecart le traiteraient deux fois, et chacun
    // compterait dans les indicateurs.
    const ouvre = fenetreRend(undefined);
    setup(buildNc({ id: UUID, pdcaCycleId: 'cycle-2' }));

    component.convert(buildNc({ id: UUID, pdcaCycleId: 'cycle-2' }));

    expect(ouvre).not.toHaveBeenCalled();
    expect(svc.convert).not.toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/pdca', 'cycle-2']);
  });

  it('renvoie au projet existant', () => {
    const ouvre = fenetreRend(undefined);
    setup(buildNc({ id: UUID, dmaicProjectId: 'projet-2' }));

    component.convert(buildNc({ id: UUID, dmaicProjectId: 'projet-2' }));

    expect(ouvre).not.toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/dmaic', 'projet-2']);
  });

  it('libere le bouton et le dit quand le serveur refuse', () => {
    fenetreRend({ method: 'PDCA', pilotId: 'u9', dueDate: null });
    svc.convert.and.returnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    const message = spyOn(TestBed.inject(MatSnackBar), 'open');
    setup();

    component.convert(buildNc({ id: UUID }));

    expect(component.acting$.value).toBeFalse();
    expect(message).toHaveBeenCalled();
    expect(router.navigate).not.toHaveBeenCalled();
  });

  it('affiche le renvoi vers le cycle dans la fiche', () => {
    fenetreRend(undefined);
    setup(buildNc({ id: UUID, pdcaCycleId: 'cycle-3' }));

    expect((fixture.nativeElement as HTMLElement)
      .querySelector('[data-test="lien-pdca"]')).not.toBeNull();
    expect((fixture.nativeElement as HTMLElement)
      .querySelector('[data-test="lien-dmaic"]')).toBeNull();
  });
});

/**
 * LES PIÈCES DU CONSTAT. Le champ n'acceptait que des images : la lettre de
 * réclamation du client, le rapport de laboratoire, le bon de livraison
 * n'avaient aucune place sur la fiche. Et une pièce qui n'est pas une image
 * rendue dans une balise `img` ne donne qu'une vignette cassée.
 */
describe('NcDetailComponent — les pièces du constat', () => {

  it('accepte les documents autant que les images', () => {
    ['application/pdf', 'image/jpeg', 'image/png', '.docx', '.xlsx']
      .forEach(t => expect(TYPES_DE_PIECE_ACCEPTES)
        .withContext(t + ' refusé au dépôt').toContain(t));
  });

  it('distingue une image d’un document, et nomme le document par son icône', () => {
    const c = NcDetailComponent.prototype;

    expect(c.estUneImage({ contentType: 'image/png' } as never)).toBeTrue();
    expect(c.estUneImage({ contentType: 'application/pdf' } as never)).toBeFalse();
    expect(c.estUneImage({} as never)).toBeFalse();

    expect(c.iconeDuType('application/pdf')).toBe('picture_as_pdf');
    expect(c.iconeDuType(
      'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet')).toBe('table_chart');
    expect(c.iconeDuType(
      'application/vnd.openxmlformats-officedocument.wordprocessingml.document'))
      .toBe('description');
    expect(c.iconeDuType(undefined)).toBe('insert_drive_file');
  });
});

/**
 * UN MOTIF NE DOIT PAS ETEINDRE LA FENETRE OU IL SE REPOND.
 *
 * <p>La mise a jour d'un document se declare DANS la fenetre de cloture, et
 * nulle part ailleurs. Si ce motif eteint le bouton, l'ecart est enferme : on
 * ne peut plus ni le clore, ni corriger la reponse qui le retient -- alors que
 * l'encart conseille justement de la corriger. C'est le verrou sans cle que
 * l'ADR 0148 avait supprime, et qu'on rouvrirait la.
 *
 * <p>Les motifs qui se levent AILLEURS, eux, doivent bien l'eteindre.
 */
describe('NcDetailComponent — le bouton de cloture reste atteignable', () => {
  let fixture: ComponentFixture<NcDetailComponent>;
  let component: NcDetailComponent;
  let svc: jasmine.SpyObj<NcService>;

  const UUID = '66666666-6666-6666-6666-666666666666';

  function setup(nc: NcResponse): void {
    svc.getNc.and.returnValue(of(nc));
    fixture = TestBed.createComponent(NcDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  function avecMotifs(...codes: string[]): NcResponse {
    return buildNc({
      id: UUID,
      blockers: codes.map(code => ({ code, count: 1 })) as never
    });
  }

  beforeEach(async () => {
    svc = jasmine.createSpyObj<NcService>('NcService',
      ['getEightDReport', 'getNc', 'listPhotos', 'subcategories', 'convert']);
    svc.subcategories.and.returnValue(of({ entries: [], defaults: true }));
    svc.getEightDReport.and.returnValue(of({} as any));
    svc.listPhotos.and.returnValue(of([]));

    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      declarations: [NcDetailComponent],
      imports: [SharedModule, UiModule, UserPickerModule, FiveWhysSharedModule,
                IshikawaSharedModule, NoopAnimationsModule, MatDatepickerModule, MatNativeDateModule,
                CapaActionPanelStubModule, CapaEvidencePanelStubModule, NcCauseAnalysisStubModule],
      providers: [
        { provide: DirectoryService, useValue: ANNUAIRE_MUET },
        { provide: AuthzService, useValue: { can: () => of(true) } },
        { provide: NcService, useValue: svc },
        { provide: ConnectivityService, useValue: new FakeConnectivity() },
        { provide: AuthService, useValue: { snapshot: () => ({ userId: 'u1' }) } },
        { provide: FiveWhysService, useValue: fiveWhysSpy() },
        { provide: IshikawaService, useValue: ishikawaSpy() },
        { provide: CapaService, useValue: { updateCase: () => of({}) } },
        { provide: ProductsService, useValue: { list: () => of([]) } },
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => UUID } } } }
      ]
    }).compileComponents();
  });

  it('laisse le bouton atteignable quand seule la mise a jour du PFMEA manque', () => {
    const nc = avecMotifs('PFMEA_UPDATE_REQUIRED');
    setup(nc);

    expect(component.blocked(nc)).toBeFalse();
  });

  it('laisse le bouton atteignable quand seule la mise a jour du plan manque', () => {
    const nc = avecMotifs('CONTROL_PLAN_UPDATE_REQUIRED');
    setup(nc);

    expect(component.blocked(nc)).toBeFalse();
  });

  /**
   * Une revision EN ATTENTE se tranche dans l'onglet des revisions : proposer
   * la cloture serait proposer un geste qu'on sait repousse.
   */
  it('eteint le bouton sur un motif qui se leve ailleurs', () => {
    const nc = avecMotifs('PFMEA_REVISION_REQUIRED');
    setup(nc);

    expect(component.blocked(nc)).toBeTrue();
  });

  /** Un motif qui se leve ailleurs l'emporte, meme accompagne. */
  it('eteint le bouton des qu’un motif se leve ailleurs, meme melange', () => {
    const nc = avecMotifs('PFMEA_UPDATE_REQUIRED', 'OPEN_ACTIONS');
    setup(nc);

    expect(component.blocked(nc)).toBeTrue();
  });

  /** Les deux motifs restent annonces : ce n'est pas l'encart qu'on allege. */
  it('nomme quand meme les motifs dans l’infobulle', () => {
    const nc = avecMotifs('PFMEA_UPDATE_REQUIRED');
    setup(nc);

    expect(component.blockersHint(nc)).toContain('PFMEA');
  });
});
