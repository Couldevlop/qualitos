import { HttpErrorResponse, HttpHeaders, HttpResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, Router } from '@angular/router';
import { of, throwError } from 'rxjs';

import { AuthzService } from '../../../../core/authz/authz.service';
import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { NcService } from '../../nc.service';
import { NcPage } from '../../nc.types';
import { NcListComponent } from './nc-list.component';

/**
 * L'extraction du registre en classeur.
 *
 * <p>Ce qui compte ici : le bouton extrait CE QUE L'ÉCRAN MONTRE — mêmes
 * filtres, mêmes noms de paramètres —, il n'appelle rien si l'on renonce, il
 * dit pourquoi quand le serveur refuse, et il ne s'affiche pas à qui n'a pas le
 * droit que le serveur exige.
 */
describe('NcListComponent (extraction en classeur)', () => {
  let fixture: ComponentFixture<NcListComponent>;
  let component: NcListComponent;
  let svc: jasmine.SpyObj<NcService>;
  let dialog: jasmine.SpyObj<MatDialog>;
  let snack: jasmine.SpyObj<MatSnackBar>;

  const emptyPage: NcPage = {
    content: [], totalElements: 0, totalPages: 0, number: 0, size: 20
  };

  /** La réponse du serveur : un classeur et le nom qu'il lui donne. */
  function classeur(nom = 'reclamations-2026-12-03.xlsx'): HttpResponse<Blob> {
    return new HttpResponse({
      body: new Blob([new Uint8Array([80, 75])]),
      headers: new HttpHeaders({ 'Content-Disposition': `attachment; filename="${nom}"` }),
      status: 200
    });
  }

  function setup(origin: string | null, toutVoir = true): void {
    svc = jasmine.createSpyObj<NcService>('NcService',
      ['listNcs', 'statistics', 'subcategories', 'exportNcsXlsx']);
    svc.listNcs.and.returnValue(of(emptyPage));
    svc.subcategories.and.returnValue(of({ entries: [], defaults: true }));
    svc.statistics.and.returnValue(of({
      tenantId: 't-1', origin: null, total: 0,
      open: 0, underAnalysis: 0, actionDefined: 0, resolved: 0, closed: 0, cancelled: 0,
      rejected: 0
    }));
    svc.exportNcsXlsx.and.returnValue(of(classeur()));

    dialog = jasmine.createSpyObj<MatDialog>('MatDialog', ['open']);
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);

    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      declarations: [NcListComponent],
      imports: [SharedModule, UiModule, NoopAnimationsModule],
      providers: [
        { provide: AuthzService, useValue: { can: () => of(toutVoir) } },
        { provide: NcService, useValue: svc },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: snack },
        { provide: Router, useValue: jasmine.createSpyObj('Router', ['navigate']) },
        { provide: ActivatedRoute, useValue: { snapshot: { data: { origin } } } }
      ]
    });
    fixture = TestBed.createComponent(NcListComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  /** Ce que la fenêtre rend : les colonnes cochées, ou rien si l'on renonce. */
  function fenetreRend(choix: string[] | undefined): void {
    dialog.open.and.returnValue({ afterClosed: () => of(choix) } as never);
  }

  function bouton(): HTMLElement | null {
    return fixture.nativeElement.querySelector('[data-test="nc-extraire-xls"]');
  }

  it('le bouton est sur la liste EXTERNE : c est le registre qu on remet au client', () => {
    setup('EXTERNAL');
    expect(bouton()).withContext('liste externe').not.toBeNull();
  });

  it('PAS DE BOUTON sur la liste interne', () => {
    setup('INTERNAL');
    expect(bouton()).withContext('liste interne').toBeNull();
  });

  it('PAS DE BOUTON SANS LE DROIT que le serveur exige : une porte peinte rend 403', () => {
    setup('EXTERNAL', false);
    expect(bouton()).toBeNull();
  });

  it('RENONCER N APPELLE RIEN', () => {
    setup('EXTERNAL');
    fenetreRend(undefined);

    component.extraireEnXls();

    expect(svc.exportNcsXlsx).not.toHaveBeenCalled();
  });

  it('une selection vide n appelle rien non plus', () => {
    setup('EXTERNAL');
    fenetreRend([]);

    component.extraireEnXls();

    expect(svc.exportNcsXlsx).not.toHaveBeenCalled();
  });

  it('LES FILTRES DE L ECRAN PARTENT AVEC LA DEMANDE, aux memes noms', () => {
    setup('EXTERNAL');
    fenetreRend(['REFERENCE', 'STATUS']);
    component.severityFilter.setValue('MAJOR');
    component.categoryFilter.setValue('PRODUCT');
    component.search.setValue('  capot  ');

    component.extraireEnXls();

    const [demande, filtres] = svc.exportNcsXlsx.calls.mostRecent().args;
    expect(demande.columns).toEqual(['REFERENCE', 'STATUS']);
    // Les mots voyagent avec la demande : le serveur n'en porte aucun.
    expect(demande.headers['REFERENCE']).toBeTruthy();
    expect(demande.values['OPEN']).toBeTruthy();
    expect(demande.sheetName).toBeTruthy();
    expect(demande.fileName).toContain('.xlsx');
    expect(filtres?.severity).toBe('MAJOR');
    expect(filtres?.category).toBe('PRODUCT');
    expect(filtres?.origin).toBe('EXTERNAL');
    // Rogné, comme la liste : « capot » et «  capot  » sont la même recherche.
    expect(filtres?.q).toBe('capot');
  });

  it('un refus se LIT : le message du serveur, pas un message generique', () => {
    setup('EXTERNAL');
    fenetreRend(['REFERENCE']);
    svc.exportNcsXlsx.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 400, error: { userMessage: 'Trop d\'écarts à extraire.' }
    })));

    component.extraireEnXls();

    expect(snack.open).toHaveBeenCalled();
    expect(snack.open.calls.mostRecent().args[0]).toBe('Trop d\'écarts à extraire.');
  });

  it('LE BOUTON SE REARME apres un echec : sinon une panne reseau le condamne', () => {
    setup('EXTERNAL');
    fenetreRend(['REFERENCE']);
    svc.exportNcsXlsx.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));

    component.extraireEnXls();

    expect(component.extraction).toBeFalse();
  });

  it('le classeur recu est enregistre, et le drapeau retombe', () => {
    setup('EXTERNAL');
    fenetreRend(['REFERENCE']);
    const url = spyOn(URL, 'createObjectURL').and.returnValue('blob:x');
    spyOn(URL, 'revokeObjectURL');

    component.extraireEnXls();

    expect(url).toHaveBeenCalled();
    expect(component.extraction).toBeFalse();
    expect(snack.open).not.toHaveBeenCalled();
  });
});
