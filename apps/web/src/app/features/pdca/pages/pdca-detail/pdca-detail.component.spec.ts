import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, Router } from '@angular/router';
import { Subject, of, throwError } from 'rxjs';

import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { UserPickerModule } from '../../../../shared/user-picker/user-picker.module';
import { PdcaStepPanelComponent } from '../../components/pdca-step-panel/pdca-step-panel.component';
import { PdcaService } from '../../pdca.service';
import { PdcaCycleResponse, PdcaStatus, PdcaStepEvidence, PdcaStepResponse } from '../../pdca.types';
import { PdcaDetailComponent } from './pdca-detail.component';
import { provideDirectoryStub } from '../../../../core/directory/testing/directory.stub';
import { PersonNameModule } from '../../../../shared/person-name/person-name.module';

const ID = '11111111-1111-1111-1111-111111111111';

function buildCycle(overrides: Partial<PdcaCycleResponse> = {}): PdcaCycleResponse {
  return {
    id: ID, tenantId: 't1', title: 'Réduction des défauts de soudure',
    description: 'Objectif -30% NC en 90j.', status: 'DO', ownerId: 'u1',
    createdAt: '2026-07-01T00:00:00Z', updatedAt: '2026-07-02T00:00:00Z',
    steps: [], ...overrides
  };
}

const STEP: PdcaStepResponse = {
  id: 's1', cycleId: ID, phase: 'PLAN', title: 'Analyse Pareto', status: 'DONE',
  createdAt: '2026-07-01T00:00:00Z', updatedAt: '2026-07-01T00:00:00Z'
};

/**
 * La fiche cycle porte les transitions de la roue de Deming : chaque garde
 * (identifiant, état terminal, action déjà en vol) évite une transition
 * illégitime que le serveur refuserait — ou pire, appliquerait deux fois.
 */
describe('PdcaDetailComponent', () => {
  let fixture: ComponentFixture<PdcaDetailComponent>;
  let component: PdcaDetailComponent;
  let pdca: jasmine.SpyObj<PdcaService>;
  let router: Router;
  let routeId: string;

  /** Monte le composant : le premier reload$ précède l'abonnement de la vue. */
  function setup(): void {
    fixture = TestBed.createComponent(PdcaDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    (component as unknown as { reload$: { next(v: void): void } }).reload$.next();
    fixture.detectChanges();
  }

  beforeEach(async () => {
    routeId = ID;
    pdca = jasmine.createSpyObj<PdcaService>('PdcaService',
      ['getCycle', 'advanceCycle', 'cancelCycle', 'updateStep',
       'listStepEvidences', 'uploadStepEvidence', 'deleteStepEvidence']);
    pdca.getCycle.and.returnValue(of(buildCycle()));
    pdca.listStepEvidences.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      declarations: [PdcaDetailComponent, PdcaStepPanelComponent],
      imports: [PersonNameModule, SharedModule, UiModule, UserPickerModule, NoopAnimationsModule],
      providers: [provideDirectoryStub(),
        { provide: PdcaService, useValue: pdca },
        // paramMap lu à la volée : chaque test choisit l'identifiant de route
        // avant de monter le composant.
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: { get: () => routeId } } } }
      ]
    }).compileComponents();

    router = TestBed.inject(Router);
    spyOn(router, 'navigate').and.resolveTo(true);
  });

  // --- garde sur l'identifiant de route ---------------------------------------

  it('refuse un identifiant malformé et renvoie vers la liste sans appeler l\'API', () => {
    routeId = '../../admin';
    const snackSpy = spyOn(TestBed.inject(MatSnackBar), 'open');
    setup();

    expect(pdca.getCycle).not.toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/pdca']);
    expect(snackSpy).toHaveBeenCalled();
    expect(component.cycle$).toBeUndefined();
  });

  // --- chargement --------------------------------------------------------------

  it('charge le cycle et rend ses étapes', () => {
    pdca.getCycle.and.returnValue(of(buildCycle({ steps: [STEP] })));
    setup();

    expect(pdca.getCycle).toHaveBeenCalledWith(ID);
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('h1')?.textContent).toContain('Réduction des défauts de soudure');
    expect(el.querySelectorAll('.steps-table tbody tr').length).toBe(1);
    expect(el.querySelector('.empty')).toBeNull();
  });

  it('invite à créer la première étape quand le cycle est vide', () => {
    setup();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.steps-table')).toBeNull();
    expect(el.querySelector('.empty')).toBeTruthy();
  });

  it('affiche un message sûr et aucune fiche quand le cycle est introuvable', fakeAsync(() => {
    pdca.getCycle.and.returnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    setup();
    tick();                 // deferredView publie l'état en macrotâche
    fixture.detectChanges();

    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.state-row.error')?.textContent).toContain('Cycle introuvable.');
    expect(el.querySelector('.info-card')).toBeNull();
  }));

  it('n\'expose pas le détail technique d\'une erreur serveur', fakeAsync(() => {
    pdca.getCycle.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 500, error: { detail: 'org.hibernate.LazyInitializationException' }
    })));
    setup();
    tick();
    fixture.detectChanges();

    const banner = (fixture.nativeElement as HTMLElement).querySelector('.state-row.error');
    expect(banner?.textContent).toContain('Erreur serveur');
    expect(banner?.textContent).not.toContain('Hibernate');
  }));

  // --- avancement de phase -----------------------------------------------------

  it('avance la phase, confirme et recharge la fiche', () => {
    setup();
    pdca.getCycle.calls.reset();
    const snackSpy = spyOn(TestBed.inject(MatSnackBar), 'open');
    pdca.advanceCycle.and.returnValue(of(buildCycle({ status: 'CHECK' })));

    component.advance('DO');

    expect(pdca.advanceCycle).toHaveBeenCalledWith(ID);
    expect(snackSpy).toHaveBeenCalled();
    expect(pdca.getCycle).toHaveBeenCalledTimes(1);   // rechargement après transition
    expect(component.acting$.value).toBeFalse();
  });

  it('n\'avance pas un cycle déjà terminé (COMPLETED / CANCELLED)', () => {
    setup();
    component.advance('COMPLETED');
    component.advance('CANCELLED');
    expect(pdca.advanceCycle).not.toHaveBeenCalled();
  });

  it('ignore un second avancement tant que le premier est en vol', () => {
    setup();
    pdca.advanceCycle.and.returnValue(new Subject<PdcaCycleResponse>());

    component.advance('DO');
    component.advance('DO');

    expect(pdca.advanceCycle).toHaveBeenCalledTimes(1);
    expect(component.acting$.value).toBeTrue();
  });

  it('signale le refus serveur sans recharger la fiche', () => {
    setup();
    pdca.getCycle.calls.reset();
    const snackSpy = spyOn(TestBed.inject(MatSnackBar), 'open');
    pdca.advanceCycle.and.returnValue(throwError(() => new HttpErrorResponse({ status: 409 })));

    component.advance('DO');

    expect(snackSpy).toHaveBeenCalledWith(
      'État incompatible — rechargez la page.', 'OK', { duration: 4000 });
    expect(pdca.getCycle).not.toHaveBeenCalled();
    expect(component.acting$.value).toBeFalse();
  });

  // --- annulation --------------------------------------------------------------

  it('annule le cycle et recharge la fiche', () => {
    setup();
    pdca.getCycle.calls.reset();
    pdca.cancelCycle.and.returnValue(of(buildCycle({ status: 'CANCELLED' })));

    component.cancel();

    expect(pdca.cancelCycle).toHaveBeenCalledWith(ID);
    expect(pdca.getCycle).toHaveBeenCalledTimes(1);
    expect(component.acting$.value).toBeFalse();
  });

  it('ignore une seconde annulation tant que la première est en vol', () => {
    setup();
    pdca.cancelCycle.and.returnValue(new Subject<PdcaCycleResponse>());
    component.cancel();
    component.cancel();
    expect(pdca.cancelCycle).toHaveBeenCalledTimes(1);
  });

  it('signale l\'échec d\'annulation avec un message sûr', () => {
    setup();
    const snackSpy = spyOn(TestBed.inject(MatSnackBar), 'open');
    pdca.cancelCycle.and.returnValue(throwError(() => new HttpErrorResponse({ status: 403 })));

    component.cancel();

    expect(snackSpy).toHaveBeenCalledWith(
      'Vous n\'avez pas les droits pour cette action.', 'OK', { duration: 4000 });
    expect(component.acting$.value).toBeFalse();
  });

  // --- ajout d'étape -----------------------------------------------------------

  it('présélectionne la phase courante dans le dialogue d\'étape et recharge après ajout', () => {
    setup();
    pdca.getCycle.calls.reset();
    const dialog = TestBed.inject(MatDialog);
    const openSpy = spyOn(dialog, 'open').and.returnValue({ afterClosed: () => of(STEP) } as never);

    component.openAddStep('CHECK');

    expect(openSpy.calls.mostRecent().args[1]?.data).toEqual({ cycleId: ID, defaultPhase: 'CHECK' });
    expect(pdca.getCycle).toHaveBeenCalledTimes(1);
  });

  it('ne présélectionne aucune phase depuis un statut hors roue', () => {
    setup();
    pdca.getCycle.calls.reset();
    const dialog = TestBed.inject(MatDialog);
    const openSpy = spyOn(dialog, 'open').and.returnValue({ afterClosed: () => of(undefined) } as never);

    component.openAddStep('COMPLETED');

    expect(openSpy.calls.mostRecent().args[1]?.data)
      .toEqual({ cycleId: ID, defaultPhase: undefined });
    expect(pdca.getCycle).not.toHaveBeenCalled();   // dialogue fermé sans étape : pas de rechargement
  });

  // --- présentation ------------------------------------------------------------

  it('classe les états terminaux de la roue', () => {
    setup();
    const terminal: PdcaStatus[] = ['COMPLETED', 'CANCELLED'];
    const running: PdcaStatus[] = ['PLAN', 'DO', 'CHECK', 'ACT'];
    terminal.forEach(s => expect(component.isTerminal(s)).withContext(s).toBeTrue());
    running.forEach(s => expect(component.isTerminal(s)).withContext(s).toBeFalse());
  });

  it('dérive les classes de badge du statut, du statut d\'étape et de la phase', () => {
    setup();
    expect(component.statusBadge('COMPLETED')).toBe('badge badge-completed');
    expect(component.stepStatusBadge('IN_PROGRESS')).toBe('badge badge-in_progress');
    expect(component.phaseColor('ACT')).toBe('phase phase-act');
  });

  it('revient à la liste des cycles', () => {
    setup();
    component.goBack();
    expect(router.navigate).toHaveBeenCalledWith(['/pdca']);
  });

  // --- preuves d'étape (§3.1, ADR 0061 et 0179) ------------------------------------

  const EVIDENCE: PdcaStepEvidence = {
    id: 'evd-1', cycleId: ID, stepId: 's1', contentType: 'application/pdf',
    sizeBytes: 1024, originalFilename: 'releve-signe.pdf',
    createdAt: '2026-08-20T09:00:00Z', url: 'https://minio.local/releve.pdf?sig=x'
  };

  it('charge les preuves à l\'ouverture et les range par étape', () => {
    pdca.getCycle.and.returnValue(of(buildCycle({ steps: [STEP] })));
    const second = { ...EVIDENCE, id: 'evd-2', originalFilename: 'photo.jpg' };
    pdca.listStepEvidences.and.returnValue(of([EVIDENCE, second]));
    setup();

    expect(pdca.listStepEvidences).toHaveBeenCalledWith(ID);
    expect(component.stepEvidences('s1')).toEqual([EVIDENCE, second]);
    expect(component.stepEvidences('inconnue')).toEqual([]);
    expect((fixture.nativeElement as HTMLElement).querySelectorAll('.steps-table .step-evidence').length).toBe(2);
  });

  it('affiche le document joint avec son lien de téléchargement', () => {
    pdca.getCycle.and.returnValue(of(buildCycle({ steps: [STEP] })));
    pdca.listStepEvidences.and.returnValue(of([EVIDENCE]));
    setup();

    const link = (fixture.nativeElement as HTMLElement)
      .querySelector<HTMLAnchorElement>('.steps-table a.step-evidence');
    expect(link?.getAttribute('href')).toBe('https://minio.local/releve.pdf?sig=x');
    expect(link?.textContent).toContain('releve-signe.pdf');
    // Ouverture en nouvel onglet sans laisser la page fille manipuler l'ouvrante.
    expect(link?.getAttribute('rel')).toContain('noopener');
  });

  it('affiche la pièce sans lien plutôt qu\'un lien mort quand l\'URL manque', () => {
    pdca.getCycle.and.returnValue(of(buildCycle({ steps: [STEP] })));
    pdca.listStepEvidences.and.returnValue(of([{ ...EVIDENCE, url: undefined }]));
    setup();

    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.steps-table a.step-evidence')).toBeNull();
    expect(el.querySelector('.steps-table span.step-evidence')?.textContent)
      .toContain('releve-signe.pdf');
  });

  it('annonce le stockage coupé', () => {
    pdca.getCycle.and.returnValue(of(buildCycle({ steps: [STEP] })));
    pdca.listStepEvidences.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 503, error: { type: 'https://qualitos.io/errors/storage-disabled' }
    })));
    setup();

    expect(component.evidenceStorageDisabled$.value).toBeTrue();
    expect((fixture.nativeElement as HTMLElement).querySelector('.storage-off')).toBeTruthy();
  });

  it('n\'invente pas une coupure de stockage sur une autre panne', () => {
    pdca.getCycle.and.returnValue(of(buildCycle({ steps: [STEP] })));
    pdca.listStepEvidences.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    setup();

    expect(component.evidenceStorageDisabled$.value).toBeFalse();
  });

  it('place la colonne « Preuve » juste après l\'échéance', () => {
    // « Pour quand » puis « et voici que c'est fait » : rejeter la pièce en fin
    // de ligne l'aurait éloignée de la date qu'elle justifie.
    pdca.getCycle.and.returnValue(of(buildCycle({ steps: [STEP] })));
    setup();

    expect(component.stepColumns)
      .toEqual(['phase', 'title', 'status', 'dueDate', 'evidence', 'updatedAt']);
    const entetes = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('.steps-table th'))
      .map(th => th.textContent?.trim());
    expect(entetes[3]).toBe('Échéance');
    expect(entetes[4]).toBe('Preuve');
  });

  // --- panneau d'étape (ADR 0179) --------------------------------------------------

  describe('panneau d\'étape', () => {
    const OTHER: PdcaStepResponse = { ...STEP, id: 's2', phase: 'CHECK', title: 'Mesurer les rebuts' };
    let el: HTMLElement;
    let answer: Subject<boolean>;
    let openDialog: jasmine.Spy;

    function open(cycle: Partial<PdcaCycleResponse> = {}): void {
      pdca.getCycle.and.returnValue(of(buildCycle({ steps: [STEP, OTHER], ...cycle })));
      setup();
      el = fixture.nativeElement;
      answer = new Subject<boolean>();
      openDialog = spyOn(TestBed.inject(MatDialog), 'open')
        .and.returnValue({ afterClosed: () => answer } as never);
      click('#pdca-step-s1');
    }

    function click(selector: string): void {
      el.querySelector<HTMLElement>(selector)!.click();
      fixture.detectChanges();
    }

    function type(value: string): void {
      const cause = el.querySelector<HTMLTextAreaElement>('#pdca-step-cause')!;
      cause.value = value;
      cause.dispatchEvent(new Event('input'));
      fixture.detectChanges();
    }

    const title = (): string | undefined => el.querySelector('.panel__title')?.textContent ?? undefined;

    it('ouvre l\'étape depuis son titre, un vrai bouton, et y pose le focus', () => {
      open();
      const row = el.querySelector<HTMLButtonElement>('#pdca-step-s1')!;
      expect(row.tagName).toBe('BUTTON');
      expect(row.getAttribute('aria-expanded')).toBe('true');
      expect(el.querySelector('#' + row.getAttribute('aria-controls'))).not.toBeNull();
      expect(title()).toBe('Analyse Pareto');
      expect(document.activeElement).toBe(el.querySelector('.panel__title'));
    });

    it('n\'ouvre qu\'un panneau à la fois, au clic sur toute la ligne', () => {
      open();
      el.querySelectorAll<HTMLElement>('.step-row')[1].click();
      fixture.detectChanges();
      expect(el.querySelectorAll('qos-pdca-step-panel').length).toBe(1);
      expect(title()).toBe('Mesurer les rebuts');
      expect(openDialog).not.toHaveBeenCalled();
    });

    it('ouvrir un document de la colonne n\'ouvre pas l\'étape', () => {
      pdca.listStepEvidences.and.returnValue(of([{ ...EVIDENCE, stepId: 's2' }]));
      open();
      const link = el.querySelector<HTMLAnchorElement>('.steps-table a.step-evidence')!;
      link.addEventListener('click', e => e.preventDefault());
      link.click();
      expect(component.openStepId).toBe('s1');
    });

    it('se referme d\'un second geste et rend le focus à la ligne', () => {
      open();
      click('#pdca-step-s1');
      expect(el.querySelector('qos-pdca-step-panel')).toBeNull();
      expect(document.activeElement).toBe(el.querySelector('#pdca-step-s1'));
    });

    it('demande avant de perdre une saisie en changeant d\'étape', () => {
      open();
      type('Pièce bridée à l\'envers');
      click('#pdca-step-s2');
      expect(openDialog).toHaveBeenCalledTimes(1);

      answer.next(false);
      fixture.detectChanges();
      expect(title()).toBe('Analyse Pareto');
      expect(el.querySelector<HTMLTextAreaElement>('#pdca-step-cause')!.value).toBe('Pièce bridée à l\'envers');

      answer.next(true);
      fixture.detectChanges();
      expect(title()).toBe('Mesurer les rebuts');
    });

    it('demande avant de perdre une saisie à la fermeture', () => {
      open();
      type('En cours');
      click('.panel__head .icon-btn');
      expect(el.querySelector('qos-pdca-step-panel')).not.toBeNull();
      answer.next(true);
      fixture.detectChanges();
      expect(el.querySelector('qos-pdca-step-panel')).toBeNull();
    });

    it('demande aussi avant ce qui clôt le cycle ou quitte la fiche', () => {
      open({ status: 'ACT' });
      type('En cours');
      pdca.advanceCycle.and.returnValue(of(buildCycle()));
      component.advance('ACT');
      component.cancel();
      component.goBack();
      expect(openDialog).toHaveBeenCalledTimes(3);
      expect(pdca.advanceCycle).not.toHaveBeenCalled();
      expect(pdca.cancelCycle).not.toHaveBeenCalled();
      expect(router.navigate).not.toHaveBeenCalled();

      component.advance('DO');
      expect(pdca.advanceCycle).toHaveBeenCalledTimes(1);
      expect(el.querySelector<HTMLTextAreaElement>('#pdca-step-cause')!.value).toBe('En cours');
    });

    it('recharge la fiche après un enregistrement et garde le panneau ouvert', () => {
      open();
      pdca.getCycle.calls.reset();
      pdca.updateStep.and.returnValue(of({ ...STEP, mainCause: 'Bridage' }));
      type('Bridage');
      click('.submit');
      expect(pdca.updateStep).toHaveBeenCalledTimes(1);
      expect(pdca.getCycle).toHaveBeenCalledTimes(1);
      expect(title()).toBe('Analyse Pareto');
    });

    for (const status of ['COMPLETED', 'CANCELLED'] as PdcaStatus[]) {
      it(`s'ouvre en lecture seule sur un cycle ${status}`, () => {
        open({ status });
        expect(el.querySelector('.submit')).toBeNull();
        expect(el.querySelector<HTMLTextAreaElement>('#pdca-step-cause')!.disabled).toBeTrue();
      });
    }
  });
});
