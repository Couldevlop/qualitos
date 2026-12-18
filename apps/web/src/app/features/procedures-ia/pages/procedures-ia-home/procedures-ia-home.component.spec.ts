import { ComponentFixture, TestBed, fakeAsync, flushMicrotasks } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { BehaviorSubject, of, throwError } from 'rxjs';

import { ProcedureWindowComponent } from '../../components/procedure-window/procedure-window.component';
import { ServiceSpy, authSpy, configureProcedureTestBed, serviceSpy } from '../../testing/procedure-testbed';
import { ProceduresIaHomeComponent } from './procedures-ia-home.component';

describe('ProceduresIaHomeComponent', () => {
  let svc: ServiceSpy;
  let fixture: ComponentFixture<ProceduresIaHomeComponent>;
  let comp: ProceduresIaHomeComponent;
  let open: jasmine.Spy;
  let params: BehaviorSubject<ReturnType<typeof convertToParamMap>>;

  function setup(query: Record<string, string> = {}): void {
    params = new BehaviorSubject(convertToParamMap(query));
    configureProcedureTestBed(svc, authSpy(), [
      { provide: ActivatedRoute, useValue: { queryParamMap: params } }
    ]);
    open = spyOn(TestBed.inject(MatDialog), 'open').and.returnValue(
      { afterClosed: () => of(undefined) } as unknown as ReturnType<MatDialog['open']>);
    spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    fixture = TestBed.createComponent(ProceduresIaHomeComponent);
    comp = fixture.componentInstance;
    fixture.detectChanges();
  }

  function text(): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  beforeEach(() => {
    svc = serviceSpy();
  });

  it('montre le bouton au milieu et les procédures à reprendre', () => {
    svc.list.and.returnValue(of([
      { id: 'p1', code: 'PR-QUA-001', titre: 'Maîtrise des NC', version: '0.1', status: 'BROUILLON', updatedAt: '2026-12-18' }]));
    setup();
    expect(text()).toContain('Générer un nouveau processus');
    expect(text()).toContain('PR-QUA-001');
    expect(text()).toContain('Brouillon');
    expect(comp.trackById(0, { id: 'p1' } as never)).toBe('p1');
  });

  it('dit quand il n’y a rien, ou quand la liste est indisponible', () => {
    svc.list.and.returnValue(of([]));
    setup();
    expect(text()).toContain('Aucune procédure pour le moment.');
  });

  it('signale une liste indisponible', () => {
    svc.list.and.returnValue(throwError(() => ({ status: 404 })));
    setup();
    expect(text()).toContain('La liste des procédures n’a pas pu être chargée.');
  });

  it('ouvre la fenêtre et relit la liste à sa fermeture', () => {
    svc.list.and.returnValue(of([]));
    setup();
    comp.open();
    expect(open).toHaveBeenCalledWith(ProcedureWindowComponent, jasmine.objectContaining({
      panelClass: ['qos-dialog-panel', 'qos-procia-panel'], data: { procedureId: null }
    }));
    expect(svc.list).toHaveBeenCalledTimes(2);
  });

  it('rouvre la procédure désignée dans l’adresse, puis l’efface', fakeAsync(() => {
    svc.list.and.returnValue(of([]));
    setup({ open: 'p9' });
    flushMicrotasks();
    expect(open.calls.mostRecent().args[1].data).toEqual({ procedureId: 'p9' });
    expect(TestBed.inject(Router).navigate).toHaveBeenCalled();
  }));
});
