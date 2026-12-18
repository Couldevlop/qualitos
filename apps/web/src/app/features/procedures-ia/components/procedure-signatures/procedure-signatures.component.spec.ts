import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Subject, of, throwError } from 'rxjs';

import { DirectoryUser } from '../../../../core/directory/directory.types';
import { ProcedureView } from '../../procedures-ia.types';
import { signatory, view } from '../../testing/procedure-fixture';
import { AuthSpy, ServiceSpy, authSpy, configureProcedureTestBed, serviceSpy } from '../../testing/procedure-testbed';
import { ProcedureSignaturesComponent, STEP_UP_TYPE, isStepUpRequired } from './procedure-signatures.component';

describe('ProcedureSignaturesComponent', () => {
  let svc: ServiceSpy;
  let auth: AuthSpy;
  let fixture: ComponentFixture<ProcedureSignaturesComponent>;
  let comp: ProcedureSignaturesComponent;
  let snack: jasmine.Spy;
  let action$: Subject<void>;
  let emitted: ProcedureView[];

  const other = (over = {}) => signatory({
    id: 'sig-2', accountId: 'acc-dp', displayName: 'Denis Directeur', email: 'denis@example.test',
    function: { code: 'DP', label: 'Directeur de production' }, pilot: false, required: false, ...over
  });

  function setup(v: ProcedureView, me = 'acc-pilot'): void {
    auth = authSpy(me);
    configureProcedureTestBed(svc, auth);
    fixture = TestBed.createComponent(ProcedureSignaturesComponent);
    comp = fixture.componentInstance;
    action$ = new Subject<void>();
    snack = spyOn(TestBed.inject(MatSnackBar), 'open').and.returnValue(
      { onAction: () => action$ } as unknown as ReturnType<MatSnackBar['open']>);
    emitted = [];
    comp.viewChange.subscribe(x => emitted.push(x));
    fixture.componentRef.setInput('view', v);
    fixture.componentRef.setInput('functions', [
      { code: 'RQ', label: 'Responsable qualité' }, { code: 'DP', label: 'Directeur de production' }]);
    fixture.detectChanges();
  }

  function text(): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  beforeEach(() => {
    svc = serviceSpy();
  });

  it('place le pilote en tête, obligatoire, avec sa fonction figée', () => {
    setup(view({ signatories: [other(), signatory()] }));
    expect(comp.rows.map(r => r.id)).toEqual(['sig-1', 'sig-2']);
    expect(comp.pilotFunctionText(comp.rows[0])).toBe('Pilote · Responsable qualité');
    expect(text()).toContain('Le pilote approuve obligatoirement');
    expect(text()).toContain('Obligatoire');
    expect(comp.hint).toBe('Validez d’abord le brouillon pour pouvoir demander les signatures.');
    expect(comp.canRequest).toBeFalse();
  });

  it('enregistre aussitôt un signataire ajouté, le pilote toujours en premier', () => {
    svc.updateSignatories.and.returnValue(of(view()));
    setup(view());
    comp.add();
    expect(svc.updateSignatories).toHaveBeenCalledWith('proc-1', [
      { id: 'sig-1', accountId: 'acc-pilot', functionCode: 'RQ', required: true },
      { id: null, accountId: null, functionCode: 'DP', required: false }
    ]);
    expect(emitted.length).toBe(1);
  });

  it('désigne une personne de l’annuaire, change sa fonction et son caractère obligatoire', () => {
    const queue = new Subject<ProcedureView>();
    svc.updateSignatories.and.returnValue(queue);
    setup(view({ signatories: [signatory(), other({ accountId: null, displayName: null, email: null })] }));
    const row = comp.rows[1];
    const user: DirectoryUser = { id: 'u', accountId: 'acc-new', displayName: 'Nina Nouvelle', email: 'nina@example.test', active: true };
    comp.onPerson(row, user);
    comp.onPerson(row, user);
    comp.onFunction(row, 'RQ');
    comp.onRequired(row, true);
    expect(svc.updateSignatories).toHaveBeenCalledTimes(1);
    expect(row.displayName).toBe('Nina Nouvelle');
    expect(row.functionLabel).toBe('Responsable qualité');
    queue.next(view());
    queue.complete();
    expect(svc.updateSignatories).toHaveBeenCalledTimes(3);
    expect(svc.updateSignatories.calls.mostRecent().args[1][1])
      .toEqual({ id: 'sig-2', accountId: 'acc-new', functionCode: 'RQ', required: true });
  });

  it('retire un signataire, jamais le pilote', () => {
    svc.updateSignatories.and.returnValue(throwError(() => ({ status: 500 })));
    setup(view({ signatories: [signatory(), other()] }));
    comp.remove(comp.rows[0]);
    expect(svc.updateSignatories).not.toHaveBeenCalled();
    comp.remove(comp.rows[1]);
    expect(svc.updateSignatories.calls.mostRecent().args[1].length).toBe(1);
    expect(snack.calls.mostRecent().args[0]).toBe('Erreur serveur — réessayez dans un instant.');
    expect(comp.rows.length).toBe(2);
  });

  it('demande les signatures sur un document validé où chacun est désigné', () => {
    svc.requestSignatures.and.returnValue(of(view({ status: 'SIGNATURE', signatories: [signatory({ status: 'REQUESTED' })] })));
    setup(view({ status: 'VALIDE', signatories: [signatory(), other({ accountId: null })] }));
    expect(comp.canRequest).toBeFalse();
    expect(comp.hint).toBe('Renseignez la personne de chaque signataire.');
    fixture.componentRef.setInput('view', view({ status: 'VALIDE' }));
    fixture.detectChanges();
    expect(comp.canRequest).toBeTrue();
    expect(comp.hint).toBe('');
    comp.request();
    expect(svc.requestSignatures).toHaveBeenCalledWith('proc-1');
    expect(snack.calls.mostRecent().args[0]).toBe('Demandes créées : envoyez-les par e-mail.');
    expect(emitted[0].status).toBe('SIGNATURE');
  });

  it('n’offre « Signer » qu’à la personne désignée sur la ligne', () => {
    setup(view({ status: 'SIGNATURE', signatories: [signatory({ status: 'REQUESTED' }), other({ status: 'REQUESTED' })] }));
    expect(comp.canSign(comp.rows[0])).toBeTrue();
    expect(comp.canSign(comp.rows[1])).toBeFalse();
    expect(text()).toContain('Envoyer la demande par e-mail');
    expect(comp.mailHref(comp.rows[1])).toContain('mailto:denis@example.test?subject=Signature%20demand%C3%A9e');
    expect(comp.statusText(comp.rows[0])).toBe('Signature demandée');
    expect(comp.statusClass(comp.rows[0])).toBe('b');
  });

  it('exige le nom exact et la case cochée, puis signe sur l’empreinte affichée', () => {
    svc.sign.and.returnValue(of(view({ status: 'APPROUVE', version: '1.0', signatories: [signatory({ status: 'SIGNED' })] })));
    setup(view({ status: 'SIGNATURE', signatories: [signatory({ status: 'REQUESTED' })] }));
    const row = comp.rows[0];
    comp.toggleSign(row);
    fixture.detectChanges();
    expect(text()).toContain('Tapez votre nom complet pour signer');
    expect(comp.certifyText()).toBe('Je certifie avoir lu ce document et j’approuve son contenu (V0.1, empreinte abcdef012345).');
    comp.typedName = 'Paule';
    comp.certified = true;
    comp.sign(row);
    expect(svc.sign).not.toHaveBeenCalled();
    expect(snack.calls.mostRecent().args[0]).toBe('Saisissez exactement le nom indiqué et cochez la case.');
    comp.typedName = ' paule pilote ';
    comp.sign(row);
    expect(svc.sign).toHaveBeenCalledWith('proc-1', 'sig-1',
      { typedName: 'paule pilote', certified: true, contentHash: 'abcdef0123456789abcdef0123456789' });
    expect(snack.calls.mostRecent().args[0]).toBe('Procédure approuvée, version 1.0.');
    expect(comp.signingId).toBeNull();
  });

  it('propose le second facteur quand le serveur l’exige, sans déconnecter', () => {
    svc.sign.and.returnValue(throwError(() => ({ status: 403, error: { type: STEP_UP_TYPE } })));
    setup(view({ status: 'SIGNATURE', signatories: [signatory({ status: 'REQUESTED' })] }));
    comp.typedName = 'Paule Pilote';
    comp.certified = true;
    comp.sign(comp.rows[0]);
    expect(snack.calls.mostRecent().args[1]).toBe('Se réauthentifier');
    action$.next();
    expect(auth.stepUp).toHaveBeenCalledWith('/procedures-ia?open=proc-1');
    auth.stepUp.and.returnValue(false);
    action$.next();
    expect(snack.calls.mostRecent().args[0]).toBe('Second facteur indisponible sur cet environnement.');
  });

  it('relit la procédure quand l’empreinte signée est périmée', () => {
    svc.sign.and.returnValue(throwError(() => ({ status: 409 })));
    svc.get.and.returnValue(of(view({ contentHash: 'neuve' })));
    setup(view({ status: 'SIGNATURE', signatories: [signatory({ status: 'REQUESTED' })] }));
    comp.typedName = 'Paule Pilote';
    comp.certified = true;
    comp.sign(comp.rows[0]);
    expect(svc.get).toHaveBeenCalledWith('proc-1');
    expect(emitted[0].contentHash).toBe('neuve');
  });

  it('décrit une signature apposée', () => {
    setup(view({ status: 'APPROUVE', signatories: [signatory({ status: 'SIGNED', signedAt: 'x', hash: '0123456789abcdef' })] }));
    expect(comp.statusText(comp.rows[0])).toBe('Signé');
    expect(comp.statusClass(comp.rows[0])).toBe('v');
    expect(comp.signedText(comp.rows[0])).toBe('le x · empreinte 0123456789ab');
    expect(comp.editable(comp.rows[0])).toBeFalse();
    expect(comp.hint).toBe('');
  });

  for (const status of ['SIGNATURE', 'APPROUVE'] as const) {
    it(`fige les signataires en ${status} : lignes, ajout et retrait, avec la raison annoncée`, () => {
      setup(view({ status, signatories: [signatory({ status: 'REQUESTED' }), other({ status: 'DRAFT' })] }));
      const el = fixture.nativeElement as HTMLElement;
      expect(comp.signatoriesFrozen).toBeTrue();
      expect(comp.editable(comp.rows[1])).toBeFalse();

      const note = el.querySelector('#procia-sig-frozen');
      expect(note?.getAttribute('role')).toBe('note');
      expect(note?.textContent).toContain('Les signataires ne changent plus une fois les signatures demandées');

      const addBtn = Array.from(el.querySelectorAll('button'))
        .find(b => (b.textContent ?? '').includes('Ajouter un signataire')) as HTMLButtonElement;
      expect(addBtn.disabled).toBeTrue();
      expect(addBtn.getAttribute('aria-describedby')).toBe('procia-sig-frozen');
      expect(Array.from(el.querySelectorAll('button')).some(b => (b.textContent ?? '').includes('Retirer'))).toBeFalse();

      comp.add();
      comp.remove(comp.rows[1]);
      expect(comp.rows.length).toBe(2);
      expect(svc.updateSignatories).not.toHaveBeenCalled();
    });
  }

  it('laisse les signataires modifiables tant que les signatures ne sont pas demandées', () => {
    setup(view({ status: 'VALIDE', signatories: [signatory(), other()] }));
    const el = fixture.nativeElement as HTMLElement;
    expect(comp.signatoriesFrozen).toBeFalse();
    expect(comp.editable(comp.rows[1])).toBeTrue();
    expect(el.querySelector('#procia-sig-frozen')).toBeNull();
    const addBtn = Array.from(el.querySelectorAll('button'))
      .find(b => (b.textContent ?? '').includes('Ajouter un signataire')) as HTMLButtonElement;
    expect(addBtn.disabled).toBeFalse();
    expect(addBtn.hasAttribute('aria-describedby')).toBeFalse();
  });

  it('reconnaît le refus « second facteur » à son type, pas au seul 403', () => {
    expect(isStepUpRequired({ status: 403, error: { type: STEP_UP_TYPE } })).toBeTrue();
    expect(isStepUpRequired({ status: 403 })).toBeFalse();
    expect(isStepUpRequired(null)).toBeFalse();
  });
});
