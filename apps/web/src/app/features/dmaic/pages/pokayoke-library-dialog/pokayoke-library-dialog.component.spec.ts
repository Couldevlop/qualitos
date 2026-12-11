import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { BehaviorSubject, of, throwError } from 'rxjs';

import { AuthzService } from '../../../../core/authz/authz.service';
import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { DmaicService } from '../../dmaic.service';
import { DeviceDetail, DeviceSummary } from '../../dmaic.types';
import { PokaYokeLibraryDialogComponent } from './pokayoke-library-dialog.component';

/**
 * La bibliothèque se modifie depuis le DMAIC : les dispositifs du client se
 * modifient ou se retirent, le catalogue de la plateforme se lit seulement, et
 * sans le droit `dmaic.manage` rien ne se modifie. Les bancs lisent le DOM
 * RENDU : c'est ce qu'on voit à l'écran qui compte.
 */
describe('PokaYokeLibraryDialogComponent', () => {

  let fixture: ComponentFixture<PokaYokeLibraryDialogComponent>;
  let component: PokaYokeLibraryDialogComponent;
  let svc: jasmine.SpyObj<DmaicService>;
  let dialog: jasmine.SpyObj<MatDialog>;
  let snack: jasmine.SpyObj<MatSnackBar>;
  let dialogRef: jasmine.SpyObj<MatDialogRef<PokaYokeLibraryDialogComponent, boolean>>;
  let droits: BehaviorSubject<boolean>;

  const sien: DeviceSummary = {
    id: 'own-1', code: 'PY-ABC-001', name: 'Gabarit asymétrique',
    type: 'PREVENTION', mechanism: 'PHYSICAL_SHAPE', own: true, sourceReference: 'Projet X — action 1'
  };
  const partage: DeviceSummary = {
    id: 'cat-1', code: 'PY-CAT-001', name: 'Détrompeur de catalogue',
    type: 'DETECTION', mechanism: 'SENSOR', own: false
  };
  const detail: DeviceDetail = { ...sien, createdAt: '2026-11-01T08:00:00Z', updatedAt: '2026-11-01T08:00:00Z' };

  async function monter(peutModifier: boolean): Promise<void> {
    svc = jasmine.createSpyObj<DmaicService>('DmaicService',
      ['listDevices', 'getDevice', 'updateDevice', 'deleteDevice']);
    svc.listDevices.and.returnValue(of({
      content: [sien, partage], totalElements: 2, totalPages: 1, number: 0, size: 100
    }));
    dialog = jasmine.createSpyObj<MatDialog>('MatDialog', ['open']);
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);
    dialogRef = jasmine.createSpyObj<MatDialogRef<PokaYokeLibraryDialogComponent, boolean>>('MatDialogRef', ['close']);
    droits = new BehaviorSubject<boolean>(peutModifier);
    const authz = jasmine.createSpyObj<AuthzService>('AuthzService', ['can']);
    authz.can.and.returnValue(droits.asObservable());

    await TestBed.resetTestingModule().configureTestingModule({
      declarations: [PokaYokeLibraryDialogComponent],
      imports: [SharedModule, UiModule, NoopAnimationsModule],
      providers: [
        { provide: DmaicService, useValue: svc },
        { provide: AuthzService, useValue: authz },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: snack },
        { provide: MatDialogRef, useValue: dialogRef }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(PokaYokeLibraryDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  function lignes(): HTMLElement[] {
    return Array.from(fixture.nativeElement.querySelectorAll('[data-test="dispositif"]'));
  }

  function dialogueRendant(valeur: unknown): void {
    dialog.open.and.returnValue({ afterClosed: () => of(valeur) } as never);
  }

  it('montre le catalogue et la bibliothèque, avec les actions sur les seuls dispositifs du client', async () => {
    await monter(true);

    const [premiere, seconde] = lignes();
    expect(lignes().length).toBe(2);
    expect(premiere.textContent).toContain('PY-ABC-001');
    expect(premiere.querySelector('[data-test="modifier"]')).not.toBeNull();
    expect(premiere.querySelector('[data-test="retirer"]')).not.toBeNull();
    expect(seconde.querySelector('[data-test="modifier"]')).toBeNull();
    expect(seconde.querySelector('[data-test="retirer"]')).toBeNull();
  });

  it('sans le droit de pilotage, rien ne se modifie', async () => {
    await monter(false);

    expect(fixture.nativeElement.querySelector('[data-test="modifier"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-test="retirer"]')).toBeNull();
  });

  it('modifie un dispositif puis relit la bibliothèque', async () => {
    await monter(true);
    svc.getDevice.and.returnValue(of(detail));
    svc.updateDevice.and.returnValue(of(detail));
    const demande = { name: 'Gabarit v2', type: 'PREVENTION' as const, mechanism: 'PHYSICAL_SHAPE' as const };
    dialogueRendant(demande);

    (lignes()[0].querySelector('[data-test="modifier"]') as HTMLButtonElement).click();

    expect(svc.getDevice).toHaveBeenCalledWith('own-1');
    expect(dialog.open.calls.mostRecent().args[1]?.data).toEqual({ device: detail });
    expect(svc.updateDevice).toHaveBeenCalledWith('own-1', demande);
    expect(svc.listDevices).toHaveBeenCalledTimes(2);
    component.close();
    expect(dialogRef.close).toHaveBeenCalledWith(true);
  });

  it('ne modifie rien quand on renonce', async () => {
    await monter(true);
    svc.getDevice.and.returnValue(of(detail));
    dialogueRendant(undefined);

    component.edit(sien);

    expect(svc.updateDevice).not.toHaveBeenCalled();
    component.close();
    expect(dialogRef.close).toHaveBeenCalledWith(false);
  });

  it('retire un dispositif après confirmation', async () => {
    await monter(true);
    svc.deleteDevice.and.returnValue(of(undefined));
    dialogueRendant(true);

    (lignes()[0].querySelector('[data-test="retirer"]') as HTMLButtonElement).click();

    expect(svc.deleteDevice).toHaveBeenCalledWith('own-1');
    expect(svc.listDevices).toHaveBeenCalledTimes(2);
  });

  it('ne retire rien sans confirmation', async () => {
    await monter(true);
    dialogueRendant(false);

    component.remove(sien);

    expect(svc.deleteDevice).not.toHaveBeenCalled();
  });

  it('dit pourquoi un dispositif déployé ne se retire pas', async () => {
    await monter(true);
    svc.deleteDevice.and.returnValue(throwError(() => ({ status: 409, error: {} })));
    dialogueRendant(true);

    component.remove(sien);

    expect(snack.open.calls.mostRecent().args[0])
      .toBe('Ce détrompeur est déployé sur un projet : détachez-le d\'abord.');
  });

  it('signale une bibliothèque illisible', async () => {
    await monter(true);
    svc.listDevices.and.returnValue(throwError(() => ({ error: {} })));

    component.refresh();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent)
      .toContain('Catalogue Poka-Yoke indisponible.');
  });
});
