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
import { NcResponse, NcSubcategory } from '../../nc.types';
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
 * CE QUI MANQUAIT AU D2 : effacer la date de fabrication, et nommer la nature
 * du constat.
 *
 * <p>LA DATE. « Absente = inchangée » rend la saisie partielle possible — sans
 * elle, enregistrer le nom du client effacerait une date déjà connue — mais
 * fermait la seule porte de sortie : une date posée par erreur, un mois deviné,
 * un lot confondu, ne pouvait plus que se REMPLACER par une autre date tout
 * aussi fausse. Or c'est sur ce jour qu'on borne un tri ou un rappel. Mieux
 * vaut une case vide qu'un jour inventé. Un composant {@code Date} de
 * formulaire ne sait pas distinguer « je n'en parle pas » de « je la retire » :
 * un drapeau explicite le dit, et le serveur ne l'écoute que vrai
 * ({@code NcServiceTest}).
 *
 * <p>LA NATURE. L'écart porte une famille — procédé, produit, documentaire — et
 * sous elle un classement fin que le catalogue décline par dizaines. Il se
 * posait à la création et NULLE PART ensuite : un écart déclaré au pied de la
 * ligne, sans le temps de choisir, restait « Procédé » tout court pour
 * toujours, hors de la famille d'indicateurs qui lui revient. Le D2 est
 * exactement l'étape où l'on décrit le problème : c'est là qu'elle se pose.
 */
describe('NcDetailComponent — effacer la date, nommer la nature (D2)', () => {

  let fixture: ComponentFixture<NcDetailComponent>;
  let component: NcDetailComponent;
  let svc: jasmine.SpyObj<NcService>;

  const NATURES: NcSubcategory[] = [
    { code: 'PROC-DERIVE', category: 'PROCESS', label: 'Dérive de procédé' },
    { code: 'PROC-REGLAGE', category: 'PROCESS', label: 'Erreur de réglage' },
    { code: 'DOC-PERIME', category: 'DOCUMENTATION', label: 'Document périmé' }
  ];

  function ecart(patch: Partial<NcResponse> = {}): NcResponse {
    return {
      id: 'nc-1', reference: 'NC-2026-1001', title: 'Joint hors tolérance',
      category: 'PROCESS', severity: 'MAJOR', status: 'ACTION_DEFINED', origin: 'EXTERNAL',
      detectedAt: '2026-11-15T00:00:00Z', createdAt: '2026-11-15T00:00:00Z',
      updatedAt: '2026-11-15T00:00:00Z', teamMembers: [], blockers: [],
      ...patch
    };
  }

  function un(test: string): HTMLElement | null {
    return (fixture.nativeElement as HTMLElement).querySelector('[data-test="' + test + '"]');
  }

  function setup(nc: NcResponse): void {
    svc.getNc.and.returnValue(of(nc));
    fixture = TestBed.createComponent(NcDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    (component as unknown as { reload$: { next(v: void): void } }).reload$.next();
    fixture.detectChanges();
  }

  async function monter(natures: NcSubcategory[] = NATURES): Promise<void> {
    svc = jasmine.createSpyObj<NcService>('NcService', [
      'getEightDReport', 'getNc', 'listPhotos', 'subcategories', 'updateNc']);
    svc.listPhotos.and.returnValue(of([]));
    svc.subcategories.and.returnValue(of({ entries: natures, defaults: true }));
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
    const dialog = jasmine.createSpyObj<MatDialog>('MatDialog', ['open']);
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
  }

  // ---------- effacer la date de fabrication ----------

  it('LE BOUTON D EFFACEMENT N APPARAIT QUE S IL Y A UNE DATE', async () => {
    await monter();
    setup(ecart());

    expect(un('date-fabrication-effacer'))
      .withContext('une croix sur un champ vide est un bouton qui ne fait rien')
      .toBeNull();
  });

  it('il apparait des que la fiche en porte une', async () => {
    await monter();
    setup(ecart({ manufacturedOn: '2026-11-28' }));

    expect(un('date-fabrication-effacer')).not.toBeNull();
  });

  it('EFFACER VIDE LE CHAMP et arme l enregistrement', async () => {
    await monter();
    setup(ecart({ manufacturedOn: '2026-11-28' }));

    component.effacerDateDeFabrication();

    expect(component.contexteForm.getRawValue().manufacturedOn).toBeNull();
    expect(component.contexteModifie)
      .withContext('sans cela le bouton « Enregistrer » resterait eteint')
      .toBeTrue();
  });

  it('LE DRAPEAU PART, et non une date nulle que le serveur lirait « inchangee »', async () => {
    await monter();
    setup(ecart({ manufacturedOn: '2026-11-28' }));
    component.effacerDateDeFabrication();

    component.enregistrerContexte();

    const corps = svc.updateNc.calls.mostRecent().args[1];
    expect(corps.clearManufacturedOn).toBeTrue();
    expect(corps.manufacturedOn).toBeUndefined();
  });

  it('et il NE part pas quand la fiche n en avait aucune : rien a effacer', async () => {
    await monter();
    setup(ecart());

    component.enregistrerContexte();

    expect(svc.updateNc.calls.mostRecent().args[1].clearManufacturedOn).toBeUndefined();
  });

  it('une date posee n envoie jamais le drapeau', async () => {
    await monter();
    setup(ecart({ manufacturedOn: '2026-11-28' }));
    component.contexteForm.patchValue({ manufacturedOn: new Date(2026, 11, 3) });

    component.enregistrerContexte();

    const corps = svc.updateNc.calls.mostRecent().args[1];
    expect(corps.manufacturedOn).toBe('2026-12-03');
    expect(corps.clearManufacturedOn).toBeUndefined();
  });

  // ---------- la nature du constat ----------

  it('OFFRE LA NATURE AU D2', async () => {
    await monter();
    setup(ecart());

    expect(un('nature-champ'))
      .withContext('le D2 est l etape ou l on decrit le probleme')
      .not.toBeNull();
  });

  it('et se TAIT quand la famille n a aucune nature : un menu a une seule ligne vide', async () => {
    await monter([{ code: 'DOC-PERIME', category: 'DOCUMENTATION', label: 'Document périmé' }]);
    setup(ecart({ category: 'PROCESS' }));

    expect(un('nature-champ')).toBeNull();
  });

  it('ne propose que les natures DE LA FAMILLE de l ecart', async () => {
    await monter();
    setup(ecart({ category: 'PROCESS' }));

    expect(component.naturesDe('PROCESS').map(n => n.code))
      .toEqual(['PROC-DERIVE', 'PROC-REGLAGE']);
    expect(component.naturesDe('DOCUMENTATION').map(n => n.code)).toEqual(['DOC-PERIME']);
  });

  it('recopie la nature de la fiche dans le champ', async () => {
    await monter();
    setup(ecart({ subcategoryCode: 'PROC-REGLAGE' }));

    expect(component.contexteForm.getRawValue().subcategoryCode).toBe('PROC-REGLAGE');
  });

  it('la nature choisie part telle quelle', async () => {
    await monter();
    setup(ecart());
    component.contexteForm.patchValue({ subcategoryCode: 'PROC-DERIVE' });
    component.natureChoisie = true;

    component.enregistrerContexte();

    expect(svc.updateNc.calls.mostRecent().args[1].subcategoryCode).toBe('PROC-DERIVE');
  });

  it('LE CHOIX VIDE EFFACE le classement : le serveur lit « vide » comme effacer', async () => {
    await monter();
    setup(ecart({ subcategoryCode: 'PROC-REGLAGE' }));
    component.contexteForm.patchValue({ subcategoryCode: '' });
    component.natureChoisie = true;

    component.enregistrerContexte();

    expect(svc.updateNc.calls.mostRecent().args[1].subcategoryCode).toBe('');
  });

  /**
   * LE DEFAUT EVITE : la nature partait a chaque enregistrement du contexte.
   *
   * <p>Le serveur REFUSE un code que le client a retire de son catalogue
   * ({@code NcSubcategoryCatalog.resolve} leve en 400). Un ecart classe sous
   * une nature supprimee depuis -- le cas normal d'un catalogue qu'on nettoie
   * -- aurait vu echouer toute saisie du D2, jusqu'au nom du client, sans que
   * personne ne rapproche le refus de la nature.
   *
   * <p>Et ne jamais renvoyer la valeur relue n'etait pas une option : la
   * chaine vide signifie « effacer », ce qui aurait retire le classement de
   * tout ecart dont on touche une autre case.
   */
  it('NON TOUCHEE, ELLE NE PART PAS : un code retire du catalogue serait refuse', async () => {
    await monter();
    setup(ecart({ subcategoryCode: 'NATURE-RETIREE-DU-CATALOGUE' }));

    component.enregistrerContexte();

    expect(svc.updateNc.calls.mostRecent().args[1].subcategoryCode)
      .withContext('« absente » laisse le classement tel quel, et ne le soumet pas')
      .toBeUndefined();
  });

  it('et le drapeau retombe a chaque relecture de la fiche', async () => {
    await monter();
    setup(ecart({ subcategoryCode: 'PROC-REGLAGE' }));
    component.natureChoisie = true;

    component.reload();

    expect(component.natureChoisie)
      .withContext('sinon un choix fait avant un rechargement partirait encore apres')
      .toBeFalse();
  });
});
