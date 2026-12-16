import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed, discardPeriodicTasks, fakeAsync, tick } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { Subject, of, throwError } from 'rxjs';

import { AuthService } from '../../../core/auth/auth.service';
import { SharedModule } from '../../../shared/shared.module';
import { UiModule } from '../../../shared/ui/ui.module';
import { OffboardingService } from '../../offboarding.service';
import { OFFBOARDING_ERRORS, OffboardingView } from '../../offboarding.types';
import { ClientOffboardingComponent, POLL_INTERVAL_MS } from './client-offboarding.component';

const NOW = Date.parse('2026-12-15T10:00:00Z');

function view(partial: Partial<OffboardingView> = {}): OffboardingView {
  return {
    tenantId: 't-1', tenantName: 'Hôpital Nord', status: 'EXPORT_READY',
    exportRequestedAt: '2026-12-01T10:00:00Z', exportedAt: '2026-12-01T10:05:00Z',
    purgeNotBefore: '2026-12-31T10:05:00Z', failureReason: null,
    archive: { sha256: 'a'.repeat(64), sizeBytes: 5 * 1024 * 1024, fileCount: 42, manifestSha256: 'b'.repeat(64) },
    purgeStartedAt: null, purgedAt: null, steps: [], certificateSha256: null, certificateAvailable: false,
    ...partial
  };
}

/** Fin de contrat : l'écran rend visibles les conditions du serveur avant le geste. */
describe('ClientOffboardingComponent', () => {
  let fixture: ComponentFixture<ClientOffboardingComponent>;
  let component: ClientOffboardingComponent;
  let svc: jasmine.SpyObj<OffboardingService>;
  let auth: jasmine.SpyObj<AuthService>;
  let dialog: jasmine.SpyObj<MatDialog>;
  let snack: jasmine.SpyObj<MatSnackBar>;
  let snackAction: Subject<void>;

  async function create(initial: () => ReturnType<OffboardingService['get']>): Promise<void> {
    svc.get.and.callFake(initial);
    fixture = TestBed.createComponent(ClientOffboardingComponent);
    component = fixture.componentInstance;
    spyOn(component as unknown as { now(): number }, 'now').and.returnValue(NOW);
    fixture.detectChanges();
  }

  function el(test: string): HTMLElement | null {
    return fixture.nativeElement.querySelector(`[data-test="${test}"]`);
  }

  beforeEach(async () => {
    svc = jasmine.createSpyObj<OffboardingService>('OffboardingService',
      ['get', 'startExport', 'sync', 'exportLink', 'purge', 'certificate']);
    auth = jasmine.createSpyObj<AuthService>('AuthService', ['stepUp']);
    dialog = jasmine.createSpyObj<MatDialog>('MatDialog', ['open']);
    snackAction = new Subject<void>();
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);
    snack.open.and.returnValue({ onAction: () => snackAction.asObservable() } as never);

    await TestBed.configureTestingModule({
      declarations: [ClientOffboardingComponent],
      imports: [SharedModule, UiModule, FormsModule, NoopAnimationsModule],
      providers: [
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { paramMap: convertToParamMap({ tenantId: 't-1' }) } } },
        { provide: OffboardingService, useValue: svc },
        { provide: AuthService, useValue: auth },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: snack }
      ]
    }).compileComponents();
  });

  it('propose de lancer l\'export quand aucune fin de contrat n\'est engagée', async () => {
    await create(() => throwError(() => new HttpErrorResponse({ status: 404 })));

    expect(component.notStarted).toBeTrue();
    expect(el('lancer-export')).not.toBeNull();
    expect(el('etape-effacement')).toBeNull();
  });

  it('affiche une erreur de chargement autre que 404 et permet de réessayer', async () => {
    await create(() => throwError(() => new HttpErrorResponse({ status: 500 })));

    expect(component.loadError).not.toBe('');
    expect(el('echec-chargement')).not.toBeNull();
  });

  it('demande confirmation avant de geler et exporter, et n\'exporte pas sans elle', async () => {
    await create(() => throwError(() => new HttpErrorResponse({ status: 404 })));
    dialog.open.and.returnValue({ afterClosed: () => of(false) } as never);

    component.confirmExport();
    expect(svc.startExport).not.toHaveBeenCalled();

    dialog.open.and.returnValue({ afterClosed: () => of(true) } as never);
    svc.startExport.and.returnValue(of(view({ status: 'EXPORT_READY' })));
    component.confirmExport();
    expect(svc.startExport).toHaveBeenCalledWith('t-1');
    expect(component.view?.status).toBe('EXPORT_READY');
  });

  it('fait le point toutes les cinq secondes pendant l\'export, puis s\'arrête', fakeAsync(() => {
    svc.get.and.returnValue(of(view({ status: 'EXPORTING', archive: null })));
    fixture = TestBed.createComponent(ClientOffboardingComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    svc.sync.and.returnValue(of(view({ status: 'EXPORTING', archive: null })));

    tick(POLL_INTERVAL_MS);
    expect(svc.sync).toHaveBeenCalledTimes(1);

    svc.sync.and.returnValue(of(view()));
    tick(POLL_INTERVAL_MS);
    expect(component.view?.status).toBe('EXPORT_READY');
    tick(POLL_INTERVAL_MS * 3);
    expect(svc.sync).toHaveBeenCalledTimes(2);
    discardPeriodicTasks();
  }));

  it('cesse de faire le point quand la page est quittée', fakeAsync(() => {
    svc.get.and.returnValue(of(view({ status: 'PURGING' })));
    svc.sync.and.returnValue(of(view({ status: 'PURGING' })));
    fixture = TestBed.createComponent(ClientOffboardingComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();

    fixture.destroy();
    tick(POLL_INTERVAL_MS * 2);
    expect(svc.sync).not.toHaveBeenCalled();
  }));

  it('signale l\'échec du point d\'avancement', fakeAsync(() => {
    svc.get.and.returnValue(of(view({ status: 'EXPORTING', archive: null })));
    svc.sync.and.returnValue(throwError(() => new HttpErrorResponse({ status: 502 })));
    fixture = TestBed.createComponent(ClientOffboardingComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();

    tick(POLL_INTERVAL_MS);
    expect(component.actionError).not.toBe('');
    discardPeriodicTasks();
  }));

  it('montre la raison d\'un export échoué et permet de le relancer', async () => {
    await create(() => of(view({ status: 'EXPORT_FAILED', failureReason: 'stockage injoignable', archive: null })));

    expect(el('raison-echec')?.textContent).toContain('stockage injoignable');
    expect(el('lancer-export')).not.toBeNull();
  });

  it('décompte les jours avant l\'effacement et le refuse avant la date', async () => {
    await create(() => of(view()));
    component.typedName = 'Hôpital Nord';

    expect(component.daysBeforePurge).toBe(17);
    expect(component.purgeAllowedByDate).toBeFalse();
    expect(component.canPurge).toBeFalse();
    expect(component.daysLabel).toContain('17');
  });

  it('n\'ouvre l\'effacement que sur le nom exact, une fois le délai écoulé', async () => {
    await create(() => of(view({ purgeNotBefore: '2026-12-14T10:00:00Z' })));

    expect(component.daysBeforePurge).toBe(0);
    component.typedName = 'hôpital nord';
    expect(component.canPurge).toBeFalse();
    component.typedName = 'Hôpital Nord';
    expect(component.canPurge).toBeTrue();

    svc.purge.and.returnValue(of(view({ status: 'PURGING', purgeNotBefore: '2026-12-14T10:00:00Z' })));
    component.purge();
    expect(svc.purge).toHaveBeenCalledWith('t-1', 'Hôpital Nord');
    expect(component.view?.status).toBe('PURGING');
    component.ngOnDestroy();
  });

  it('ne lance rien quand l\'effacement n\'est pas permis', async () => {
    await create(() => of(view()));
    component.purge();
    expect(svc.purge).not.toHaveBeenCalled();
  });

  it('redemande le second facteur quand le serveur l\'exige', async () => {
    await create(() => of(view({ purgeNotBefore: '2026-12-14T10:00:00Z' })));
    component.typedName = 'Hôpital Nord';
    svc.purge.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 403, error: { type: OFFBOARDING_ERRORS.stepUpRequired }
    })));
    auth.stepUp.and.returnValue(true);

    component.purge();
    snackAction.next();

    expect(auth.stepUp).toHaveBeenCalledWith('/platform/clients/t-1/offboarding');
    expect(component.actionError).toBe('');
  });

  it('dit quand le second facteur est indisponible', async () => {
    await create(() => of(view({ purgeNotBefore: '2026-12-14T10:00:00Z' })));
    component.typedName = 'Hôpital Nord';
    svc.purge.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 403, error: { type: OFFBOARDING_ERRORS.stepUpRequired }
    })));
    auth.stepUp.and.returnValue(false);

    component.purge();
    snackAction.next();

    expect(snack.open).toHaveBeenCalledTimes(2);
  });

  it('affiche la phrase du serveur pour un refus nommé, la nôtre à défaut', async () => {
    await create(() => of(view({ purgeNotBefore: '2026-12-14T10:00:00Z' })));
    component.typedName = 'Hôpital Nord';

    svc.purge.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { type: OFFBOARDING_ERRORS.tooEarly, detail: 'Effacement possible le 31/12/2026.' }
    })));
    component.purge();
    expect(component.actionError).toBe('Effacement possible le 31/12/2026.');

    svc.purge.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 422, error: { type: OFFBOARDING_ERRORS.nameMismatch }
    })));
    component.purge();
    expect(component.actionError).toContain('nom');

    svc.purge.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 409, error: { type: OFFBOARDING_ERRORS.state, detail: 'ligne 1\nligne 2' }
    })));
    component.purge();
    expect(component.actionError).not.toContain('ligne 2');

    svc.purge.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    component.purge();
    expect(component.actionError).not.toBe('');
  });

  it('ouvre le lien de l\'archive, et signale son échec', async () => {
    await create(() => of(view()));
    const open = spyOn(component as unknown as { openUrl(u: string): void }, 'openUrl');
    svc.exportLink.and.returnValue(of({ url: 'https://s3/x.zip', expiresAt: '2026-12-15T10:10:00Z' }));

    component.downloadArchive();
    expect(open).toHaveBeenCalledWith('https://s3/x.zip');

    svc.exportLink.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    component.downloadArchive();
    expect(component.actionError).not.toBe('');
  });

  it('télécharge le certificat une fois les données effacées', async () => {
    await create(() => of(view({
      status: 'PURGED', purgedAt: '2027-01-02T10:00:00Z', certificateSha256: 'c'.repeat(64), certificateAvailable: true,
      steps: [{ step: 'QUALITY_ENGINE', done: true, completedAt: '2027-01-02T09:00:00Z', rows: 120, items: 8 }]
    })));
    const save = spyOn(component as unknown as { saveBlob(b: Blob, n: string): void }, 'saveBlob');
    svc.certificate.and.returnValue(of(new Blob(['%PDF'])));

    expect(el('certificat')).not.toBeNull();
    component.downloadCertificate();
    expect(save).toHaveBeenCalledWith(jasmine.any(Blob), 'certificat-effacement-t-1.pdf');

    svc.certificate.and.returnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    component.downloadCertificate();
    expect(component.actionError).not.toBe('');
  });

  it('nomme chaque part de l\'effacement et chaque état', async () => {
    await create(() => of(view()));
    for (const s of ['QUALITY_ENGINE', 'IOT_HUB', 'IDENTITY', 'CORE'] as const) {
      expect(component.stepLabel(s)).not.toBe('');
    }
    for (const s of ['EXPORTING', 'EXPORT_FAILED', 'EXPORT_READY', 'PURGING', 'PURGED', null] as const) {
      expect(component.statusLabel(s)).not.toBe('');
    }
  });

  it('formate la taille de l\'archive dans une unité lisible', async () => {
    await create(() => of(view()));
    expect(component.formatBytes(512)).toContain('512');
    expect(component.formatBytes(5 * 1024 * 1024)).toContain('5');
  });
});
