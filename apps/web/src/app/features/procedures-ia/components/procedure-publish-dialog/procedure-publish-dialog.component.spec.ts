import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { of, throwError } from 'rxjs';

import { view } from '../../testing/procedure-fixture';
import { ServiceSpy, authSpy, configureProcedureTestBed, serviceSpy } from '../../testing/procedure-testbed';
import { ProcedurePublishDialogComponent } from './procedure-publish-dialog.component';

describe('ProcedurePublishDialogComponent', () => {
  let svc: ServiceSpy;
  let fixture: ComponentFixture<ProcedurePublishDialogComponent>;
  let comp: ProcedurePublishDialogComponent;
  let ref: jasmine.SpyObj<MatDialogRef<ProcedurePublishDialogComponent>>;

  function setup(): void {
    ref = jasmine.createSpyObj('MatDialogRef', ['close']);
    configureProcedureTestBed(svc, authSpy(), [
      { provide: MAT_DIALOG_DATA, useValue: { procedureId: 'proc-1' } },
      { provide: MatDialogRef, useValue: ref }
    ]);
    fixture = TestBed.createComponent(ProcedurePublishDialogComponent);
    comp = fixture.componentInstance;
    fixture.detectChanges();
  }

  beforeEach(() => {
    svc = serviceSpy();
  });

  it('propose les processus documentaires dans leur ordre, le premier choisi', () => {
    svc.documentProcesses.and.returnValue(of([
      { id: 'b', name: 'Support', position: 2 }, { id: 'a', name: 'Réalisation', position: 1 }]));
    setup();
    expect(comp.processes!.map(p => p.id)).toEqual(['a', 'b']);
    expect(comp.processId).toBe('a');
    expect(comp.canSubmit).toBeTrue();
  });

  it('crée le document sous le processus choisi et rend la procédure', () => {
    svc.documentProcesses.and.returnValue(of([{ id: 'a', name: 'Réalisation', position: 1 }]));
    const published = view({ gedDocumentId: 'doc-1', gedDocumentCode: 'PR-QUA-001' });
    svc.publish.and.returnValue(of(published));
    setup();
    comp.submit();
    expect(svc.publish).toHaveBeenCalledWith('proc-1', 'a');
    expect(ref.close).toHaveBeenCalledWith(published);
  });

  it('dit ce qui manque ou ce qui a échoué', () => {
    svc.documentProcesses.and.returnValue(of([]));
    setup();
    expect(comp.canSubmit).toBeFalse();
    comp.submit();
    expect(svc.publish).not.toHaveBeenCalled();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Aucun processus documentaire');
    comp.cancel();
    expect(ref.close).toHaveBeenCalledWith();
  });

  it('signale un chargement ou une création refusés', () => {
    svc.documentProcesses.and.returnValue(throwError(() => ({ status: 500 })));
    setup();
    expect(comp.loadError).toBe('Erreur serveur — réessayez dans un instant.');
    comp.processId = 'a';
    svc.publish.and.returnValue(throwError(() => ({ status: 409 })));
    comp.submit();
    expect(comp.error).toBe('État incompatible — rechargez la page.');
    expect(comp.busy).toBeFalse();
  });
});
