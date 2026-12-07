import { HttpErrorResponse, HttpHeaders, HttpResponse } from '@angular/common/http';
import { AuthzService } from '../../../../core/authz/authz.service';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';

import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { SuppliersService } from '../../suppliers.service';
import { NonConformityPage, SupplierPage, SupplierResponse } from '../../suppliers.types';
import { SupplierNcListComponent } from './supplier-nc-list.component';

/**
 * L'extraction du registre des écarts fournisseurs.
 *
 * <p>Ce qui compte ici : le bouton extrait CE QUE L'ÉCRAN MONTRE — les trois
 * filtres, portée sur un fournisseur comprise —, il n'appelle rien si l'on
 * renonce, et il dit pourquoi quand le serveur refuse.
 */
describe('SupplierNcListComponent (extraction en classeur)', () => {
  let fixture: ComponentFixture<SupplierNcListComponent>;
  let component: SupplierNcListComponent;
  let svc: jasmine.SpyObj<SuppliersService>;
  let dialog: jasmine.SpyObj<MatDialog>;
  let snack: jasmine.SpyObj<MatSnackBar>;

  const videPage = { content: [], totalElements: 0, totalPages: 0, number: 0, size: 50 };

  function classeur(nom = 'nc-fournisseurs-2026-12-03.xlsx'): HttpResponse<Blob> {
    return new HttpResponse({
      body: new Blob([new Uint8Array([80, 75])]),
      headers: new HttpHeaders({ 'Content-Disposition': `attachment; filename="${nom}"` }),
      status: 200
    });
  }

  async function setup(scopedId: string | null = null): Promise<void> {
    svc = jasmine.createSpyObj<SuppliersService>('SuppliersService',
      ['get', 'list', 'listAllNcs', 'exportNcsXlsx']);
    svc.get.and.returnValue(of({ id: 's-1', code: 'ACME', name: 'Acme' } as SupplierResponse));
    svc.list.and.returnValue(of(
      { content: [], totalElements: 0, totalPages: 0, number: 0, size: 1 } as SupplierPage));
    svc.listAllNcs.and.returnValue(of(videPage as NonConformityPage));
    svc.exportNcsXlsx.and.returnValue(of(classeur()));
    dialog = jasmine.createSpyObj<MatDialog>('MatDialog', ['open']);
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);

    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      declarations: [SupplierNcListComponent],
      imports: [SharedModule, UiModule, NoopAnimationsModule],
      providers: [
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap(scopedId ? { id: scopedId } : {}) } }
        },
        { provide: SuppliersService, useValue: svc },
        { provide: MatDialog, useValue: dialog },
        { provide: AuthzService, useValue: { can: () => of(true) } },
        { provide: MatSnackBar, useValue: snack }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(SupplierNcListComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  function fenetreRend(choix: string[] | undefined): void {
    dialog.open.and.returnValue({ afterClosed: () => of(choix) } as never);
  }

  it('le bouton est sur la liste', async () => {
    await setup();
    expect(fixture.nativeElement.querySelector('[data-test="nc-extraire-xls"]')).not.toBeNull();
  });

  it('RENONCER N APPELLE RIEN', async () => {
    await setup();
    fenetreRend(undefined);

    component.extraireEnXls();

    expect(svc.exportNcsXlsx).not.toHaveBeenCalled();
  });

  it('une selection vide n appelle rien non plus', async () => {
    await setup();
    fenetreRend([]);

    component.extraireEnXls();

    expect(svc.exportNcsXlsx).not.toHaveBeenCalled();
  });

  it('LES FILTRES DE L ECRAN PARTENT AVEC LA DEMANDE', async () => {
    await setup();
    fenetreRend(['REFERENCE', 'STATUS']);
    component.filters.patchValue({ status: 'RESOLVED', severity: 'CRITICAL' });

    component.extraireEnXls();

    const [demande, filtres] = svc.exportNcsXlsx.calls.mostRecent().args;
    expect(demande.columns).toEqual(['REFERENCE', 'STATUS']);
    expect(demande.headers['REFERENCE']).toBeTruthy();
    expect(demande.values['OPEN']).toBeTruthy();
    expect(demande.values['YES']).toBeTruthy();
    expect(demande.sheetName).toBeTruthy();
    expect(demande.fileName).toContain('.xlsx');
    expect(filtres?.status).toBe('RESOLVED');
    expect(filtres?.severity).toBe('CRITICAL');
  });

  it('LA PORTEE SUR UN FOURNISSEUR EST RESPECTEE : on n extrait pas les ecarts des autres', async () => {
    await setup('s-42');
    fenetreRend(['REFERENCE']);

    component.extraireEnXls();

    const [, filtres] = svc.exportNcsXlsx.calls.mostRecent().args;
    expect(filtres?.supplierId).toBe('s-42');
  });

  it('un refus se LIT : le message du serveur, pas un message generique', async () => {
    await setup();
    fenetreRend(['REFERENCE']);
    svc.exportNcsXlsx.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 400, error: { userMessage: "Trop d'écarts fournisseurs à extraire." }
    })));

    component.extraireEnXls();

    expect(snack.open).toHaveBeenCalled();
    expect(snack.open.calls.mostRecent().args[0]).toBe("Trop d'écarts fournisseurs à extraire.");
  });

  it('LE BOUTON SE REARME apres un echec : sinon une panne reseau le condamne', async () => {
    await setup();
    fenetreRend(['REFERENCE']);
    svc.exportNcsXlsx.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));

    component.extraireEnXls();

    expect(component.extraction).toBeFalse();
  });

  it('le classeur recu est enregistre, et le drapeau retombe', async () => {
    await setup();
    fenetreRend(['REFERENCE']);
    const url = spyOn(URL, 'createObjectURL').and.returnValue('blob:x');
    spyOn(URL, 'revokeObjectURL');

    component.extraireEnXls();

    expect(url).toHaveBeenCalled();
    expect(component.extraction).toBeFalse();
    expect(snack.open).not.toHaveBeenCalled();
  });
});
