import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { AuthService } from '../../../../core/auth/auth.service';
import { FmeaService } from '../../fmea.service';
import { FmeaProjectResponse } from '../../fmea.types';
import { FmeaCreateDialogComponent, FmeaCreateDialogData } from './fmea-create-dialog.component';

/**
 * La création d'un projet FMEA.
 *
 * <p>Ce qui compte ici : ouverte depuis l'onglet PFMEA d'un produit, elle
 * RATTACHE LE PRODUIT EN UN SEUL APPEL et impose le type — sans quoi on
 * créerait depuis cet onglet un projet qui n'y apparaîtrait jamais. Ouverte
 * depuis la liste FMEA, elle laisse le choix comme avant.
 */
describe('FmeaCreateDialogComponent', () => {
  let fixture: ComponentFixture<FmeaCreateDialogComponent>;
  let component: FmeaCreateDialogComponent;
  let svc: jasmine.SpyObj<FmeaService>;
  let ref: jasmine.SpyObj<MatDialogRef<FmeaCreateDialogComponent, FmeaProjectResponse>>;
  let auth: jasmine.SpyObj<AuthService>;
  let snack: { open: jasmine.Spy };

  const cree = { id: 'f-1', code: 'PFMEA-A', name: 'Assemblage' } as FmeaProjectResponse;

  async function setup(data?: FmeaCreateDialogData): Promise<void> {
    svc = jasmine.createSpyObj<FmeaService>('FmeaService', ['create']);
    svc.create.and.returnValue(of(cree));
    ref = jasmine.createSpyObj('MatDialogRef', ['close']);
    auth = jasmine.createSpyObj<AuthService>('AuthService', ['snapshot']);
    auth.snapshot.and.returnValue({ userId: 'u-1' } as never);
    snack = { open: jasmine.createSpy('open') };

    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      declarations: [FmeaCreateDialogComponent],
      imports: [SharedModule, UiModule, NoopAnimationsModule],
      providers: [
        { provide: FmeaService, useValue: svc },
        { provide: MatDialogRef, useValue: ref },
        { provide: AuthService, useValue: auth },
        { provide: MatSnackBar, useValue: snack },
        { provide: MAT_DIALOG_DATA, useValue: data ?? null }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(FmeaCreateDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  function remplir(): void {
    component.form.patchValue({ code: 'PFMEA-A', name: 'Assemblage' });
  }

  it('SANS DONNEE le type reste au choix : la liste FMEA ouvre ainsi', async () => {
    await setup();

    expect(component.typeImpose).toBeFalse();
    expect(fixture.nativeElement.querySelector('mat-select')).not.toBeNull();
  });

  it('LE TYPE IMPOSE EST POSE SUR LE FORMULAIRE, et son champ disparait', async () => {
    await setup({ productId: 'p-1', lockedType: 'PROCESS_FMEA' });

    expect(component.typeImpose).toBeTrue();
    expect(component.form.controls.type.value).toBe('PROCESS_FMEA');
    expect(fixture.nativeElement.querySelector('mat-select'))
      .withContext('un champ fige laisse croire qu on peut en changer')
      .toBeNull();
  });

  it('LE PRODUIT PART AVEC LA CREATION : un seul appel, aucun projet orphelin', async () => {
    await setup({ productId: 'p-42', lockedType: 'PROCESS_FMEA' });
    remplir();

    component.submit();

    expect(svc.create).toHaveBeenCalledTimes(1);
    const envoye = svc.create.calls.mostRecent().args[0];
    expect(envoye.productId).toBe('p-42');
    expect(envoye.type).toBe('PROCESS_FMEA');
    expect(envoye.createdBy).toBe('u-1');
  });

  it('sans produit, rien n est rattache : la liste FMEA cree un projet libre', async () => {
    await setup();
    remplir();

    component.submit();

    expect(svc.create.calls.mostRecent().args[0].productId).toBeUndefined();
  });

  it('le projet cree est RENDU a l appelant, qui en a besoin pour recharger', async () => {
    await setup({ productId: 'p-1', lockedType: 'PROCESS_FMEA' });
    remplir();

    component.submit();

    expect(ref.close).toHaveBeenCalledWith(cree);
  });

  it('UN FORMULAIRE INCOMPLET N APPELLE RIEN', async () => {
    await setup();

    component.submit();

    expect(svc.create).not.toHaveBeenCalled();
    expect(component.form.controls.code.touched).toBeTrue();
  });

  it('un code aux caracteres refuses par le serveur est refuse ICI aussi', async () => {
    await setup();
    component.form.patchValue({ code: 'PFMEA/A', name: 'x' });

    component.submit();

    expect(component.form.controls.code.hasError('pattern')).toBeTrue();
    expect(svc.create).not.toHaveBeenCalled();
  });

  it('UN REFUS NE FERME PAS LE DIALOGUE : la saisie doit rester corrigeable', async () => {
    await setup({ productId: 'p-1', lockedType: 'PROCESS_FMEA' });
    svc.create.and.returnValue(throwError(() => ({ status: 409 })));
    remplir();

    component.submit();

    expect(ref.close).not.toHaveBeenCalled();
    expect(snack.open).toHaveBeenCalled();
    expect(component.submitting).toBeFalse();
  });

  it('sans session, aucune creation n est tentee', async () => {
    await setup();
    auth.snapshot.and.returnValue(null as never);
    remplir();

    component.submit();

    expect(svc.create).not.toHaveBeenCalled();
    expect(snack.open).toHaveBeenCalled();
  });

  it('renoncer rend undefined, et non un projet', async () => {
    await setup();

    component.cancel();

    expect(ref.close).toHaveBeenCalledWith();
  });
});
