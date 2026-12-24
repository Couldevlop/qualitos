import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatNativeDateModule } from '@angular/material/core';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';

import { AuthService } from '../../../../core/auth/auth.service';
import { AuthzService } from '../../../../core/authz/authz.service';
import { ConnectivityService } from '../../../../core/offline/connectivity.service';
import { DirectoryService } from '../../../../core/directory/directory.service';
import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { UserPickerModule } from '../../../../shared/user-picker/user-picker.module';
import { FiveWhysSharedModule } from '../../../five-whys/five-whys-shared.module';
import { FiveWhysService } from '../../../five-whys/five-whys.service';
import { IshikawaSharedModule } from '../../../ishikawa/ishikawa-shared.module';
import { IshikawaService } from '../../../ishikawa/ishikawa.service';
import { CapaService } from '../../../capa/capa.service';
import { ProductsService } from '../../../products/products.service';
import { NcService } from '../../nc.service';
import { NcResponse } from '../../nc.types';
import {
  NcCauseAnalysisComponent
} from '../../components/nc-cause-analysis/nc-cause-analysis.component';
import { NcDetailComponent } from './nc-detail.component';
import {
  CapaActionPanelStubModule
} from '../../../capa/components/capa-action-panel/testing/capa-action-panel.stub';
import {
  CapaEvidencePanelStubModule
} from '../../../capa/components/capa-evidence-panel/testing/capa-evidence-panel.stub';
import { NcPhotoAnalysisStubModule } from '../../components/nc-photo-analysis/testing/nc-photo-analysis.stub';

/**
 * CE QU'IL RESTE À FAIRE AVANT DE POUVOIR RÉSOUDRE — et rien d'autre.
 *
 * <p>Deux étapes seulement mènent à la résolution : instruire l'écart, et y
 * inscrire une action. La fenêtre de refus les réclamait toutes les deux dès
 * que l'écart était ouvert, sans regarder s'il en avait déjà une.
 *
 * <p>Le cas naît de l'ENDIGUEMENT : on consigne le lot avant de savoir
 * pourquoi, donc le dossier d'actions existe et la cause, non. « Puis
 * inscrivez au moins une action » réclamait alors un geste déjà fait, visible
 * sur la même page au D3. Relevé en recette le 30 novembre 2026.
 */
describe('NcDetailComponent — l’étape qui manque avant la résolution', () => {

  let fixture: ComponentFixture<NcDetailComponent>;
  let component: NcDetailComponent;
  let svc: jasmine.SpyObj<NcService>;
  let dialog: jasmine.SpyObj<MatDialog>;

  function ecart(patch: Partial<NcResponse> = {}): NcResponse {
    return {
      id: 'nc-1', reference: 'Int-NC-2026-0009', title: 'Lot 24-118 bloqué',
      category: 'PRODUCT', severity: 'MAJOR', status: 'OPEN', origin: 'INTERNAL',
      detectedAt: '2026-11-27T00:00:00Z', createdAt: '2026-11-27T00:00:00Z',
      updatedAt: '2026-11-27T00:00:00Z', teamMembers: [], blockers: [],
      ...patch
    };
  }

  /** Le texte que la fenêtre de refus a reçu. */
  function message(): string {
    const data = dialog.open.calls.mostRecent().args[1]?.data as { message: string };
    return data.message;
  }

  function setup(nc: NcResponse): NcResponse {
    svc.getNc.and.returnValue(of(nc));
    fixture = TestBed.createComponent(NcDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    (component as unknown as { reload$: { next(v: void): void } }).reload$.next();
    fixture.detectChanges();
    return nc;
  }

  beforeEach(async () => {
    svc = jasmine.createSpyObj<NcService>('NcService', [
      'getEightDReport', 'getNc', 'listPhotos', 'subcategories', 'updateNc']);
    svc.listPhotos.and.returnValue(of([]));
    svc.subcategories.and.returnValue(of({ entries: [], defaults: true }));
    svc.getEightDReport.and.returnValue(of({}) as never);
    svc.updateNc.and.returnValue(of(ecart()));
    const ishikawa = jasmine.createSpyObj<IshikawaService>('IshikawaService',
      ['listForNc', 'createDiagram']);
    ishikawa.listForNc.and.returnValue(of([]));
    const fiveWhys = jasmine.createSpyObj<FiveWhysService>('FiveWhysService',
      ['listForNc', 'create']);
    fiveWhys.listForNc.and.returnValue(of([]));
    const annuaire = jasmine.createSpyObj<DirectoryService>('DirectoryService',
      ['search', 'getByAccount']);
    annuaire.search.and.returnValue(
      of({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }));
    annuaire.getByAccount.and.returnValue(throwError(() => ({ status: 404 })));
    dialog = jasmine.createSpyObj<MatDialog>('MatDialog', ['open']);
    dialog.open.and.returnValue({ afterClosed: () => of(undefined) } as never);

    await TestBed.configureTestingModule({
      declarations: [NcDetailComponent, NcCauseAnalysisComponent],
      imports: [SharedModule, UiModule, UserPickerModule, FiveWhysSharedModule,
                IshikawaSharedModule, NoopAnimationsModule, MatDatepickerModule,
                MatNativeDateModule, CapaActionPanelStubModule, CapaEvidencePanelStubModule, NcPhotoAnalysisStubModule],
      providers: [
        provideRouter([]),
        { provide: NcService, useValue: svc },
        { provide: IshikawaService, useValue: ishikawa },
        { provide: CapaService, useValue: { updateCase: () => of({}) } },
        { provide: ProductsService, useValue: { list: () => of([]) } },
        { provide: FiveWhysService, useValue: fiveWhys },
        { provide: DirectoryService, useValue: annuaire },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: jasmine.createSpyObj('MatSnackBar', ['open']) },
        { provide: AuthzService, useValue: { can: () => of(true) } },
        { provide: AuthService, useValue: { snapshot: () => ({ userId: 'u1' }) } },
        { provide: ConnectivityService, useValue: { online$: of(true), isOnline: () => true } },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ id: 'nc-1' }) } }
        }
      ]
    }).compileComponents();
  });

  /**
   * L'ÉCART ENDIGUÉ PORTE DÉJÀ SON ACTION. Lui en réclamer une seconde
   * désignait un geste accompli, et laissait chercher sur l'écran ce qui y
   * était déjà.
   */
  it('ne réclame pas une action à l’écart qui en porte déjà une', () => {
    const n = setup(ecart({ status: 'OPEN', capaCaseId: 'capa-1' }));

    component.openResolve(n);

    expect(dialog.open).toHaveBeenCalled();
    expect(message()).toContain('porte déjà une action');
    expect(message()).toContain('Analyser');
    expect(message()).not.toContain('inscrivez au moins une action');
  });

  /**
   * L'écart déclaré SANS DOSSIER, lui, a bien les deux gestes devant lui : la
   * phrase d'origine reste la bonne, et la corriger partout aurait fait perdre
   * la seule qui disait vrai.
   */
  it('réclame les deux gestes à l’écart qu’aucune action ne traite', () => {
    const n = setup(ecart({ status: 'OPEN', capaCaseId: undefined }));

    component.openResolve(n);

    expect(message()).toContain("n'est pas encore instruit");
    expect(message()).toContain('inscrivez au moins une action');
  });

  /**
   * Instruit mais sans action : c'est l'autre étape, et elle ne bouge pas.
   */
  it('renvoie à l’inscription d’une action sur un écart en analyse', () => {
    const n = setup(ecart({ status: 'UNDER_ANALYSIS' }));

    component.openResolve(n);

    expect(message()).toContain("Aucune action n'est encore inscrite");
  });
});
