import { HttpErrorResponse } from '@angular/common/http';
import { LOCALE_ID, SimpleChange } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, Subject, throwError } from 'rxjs';

import { provideDirectoryStub, STUB_PERSON } from '../../../../core/directory/testing/directory.stub';
import { PersonNameModule } from '../../../../shared/person-name/person-name.module';
import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { UserPickerModule } from '../../../../shared/user-picker/user-picker.module';
import { PdcaService } from '../../pdca.service';
import { PdcaPhase, PdcaStepEvidence, PdcaStepResponse } from '../../pdca.types';
import { PdcaStepPanelComponent } from './pdca-step-panel.component';

const STEP: PdcaStepResponse = {
  id: 's1', cycleId: 'c1', phase: 'PLAN', title: 'Analyser le Pareto des rebuts', status: 'PENDING',
  createdAt: '2026-07-01T00:00:00Z', updatedAt: '2026-07-01T00:00:00Z'
};

const EVIDENCE: PdcaStepEvidence = {
  id: 'e1', cycleId: 'c1', stepId: 's1', contentType: 'application/pdf', sizeBytes: 12,
  originalFilename: 'releve.pdf', createdAt: '2026-08-20T09:00:00Z', url: 'https://minio.local/releve.pdf?sig=x'
};

const LIMIT = 'Dépôt refusé — 5 documents par étape et 25 Mo par cycle au maximum, sur un cycle en cours.';

describe('PdcaStepPanelComponent', () => {
  let fixture: ComponentFixture<PdcaStepPanelComponent>;
  let panel: PdcaStepPanelComponent;
  let el: HTMLElement;
  let pdca: jasmine.SpyObj<PdcaService>;
  let snack: jasmine.Spy;

  beforeEach(async () => {
    pdca = jasmine.createSpyObj<PdcaService>('PdcaService',
      ['updateStep', 'uploadStepEvidence', 'deleteStepEvidence']);
    await TestBed.configureTestingModule({
      declarations: [PdcaStepPanelComponent],
      imports: [PersonNameModule, SharedModule, UiModule, UserPickerModule, NoopAnimationsModule],
      providers: [provideDirectoryStub(), { provide: PdcaService, useValue: pdca }, { provide: LOCALE_ID, useValue: 'fr' }]
    }).compileComponents();
    snack = spyOn(TestBed.inject(MatSnackBar), 'open');
  });

  function show(step: Partial<PdcaStepResponse> = {}, inputs: Partial<PdcaStepPanelComponent> = {}): void {
    fixture = TestBed.createComponent(PdcaStepPanelComponent);
    panel = fixture.componentInstance;
    el = fixture.nativeElement;
    fixture.componentRef.setInput('cycleId', 'c1');
    fixture.componentRef.setInput('step', { ...STEP, ...step });
    for (const [name, value] of Object.entries(inputs)) { fixture.componentRef.setInput(name, value); }
    fixture.detectChanges();
  }

  function setInput(name: string, value: unknown): void {
    fixture.componentRef.setInput(name, value);
    fixture.detectChanges();
  }

  function type(selector: string, value: string): void {
    const field = el.querySelector<HTMLInputElement>(selector)!;
    field.value = value;
    field.dispatchEvent(new Event(field.tagName === 'SELECT' ? 'change' : 'input'));
    fixture.detectChanges();
  }

  function submit(): void {
    el.querySelector<HTMLButtonElement>('.submit')!.click();
    fixture.detectChanges();
  }

  function files(...names: string[]): HTMLInputElement {
    const input = document.createElement('input');
    Object.defineProperty(input, 'files', { value: names.map(n => new File(['%PDF'], n, { type: 'application/pdf' })) });
    return input;
  }

  const labels = (): string[] => Array.from(el.querySelectorAll('.field__label'))
    .map(l => l.textContent!.trim());
  const result = (): string => el.querySelector('.result')!.textContent!.trim();

  // --- contenu de la maquette, phase par phase -----------------------------------

  const CONTENT: Array<[PdcaPhase, string[]]> = [
    ['PLAN', ['Échéance', 'Cause principale', 'Commentaires']],
    ['DO', ['Échéance', 'Action réalisée', 'Date de mise en place']],
    ['CHECK', ['Échéance', 'Départ → cible', 'Valeur mesurée', 'Commentaires']],
    ['ACT', ['Échéance', 'Décision', 'Suite à donner']]
  ];
  for (const [phase, expected] of CONTENT) {
    it(`montre les champs de la phase ${phase}, dans l'ordre de la maquette`, () => {
      show({ phase });
      expect(el.querySelector('.pill')?.textContent).toBe(phase);
      expect(el.querySelector('h2')?.textContent).toBe(STEP.title);
      expect(el.querySelector('qos-user-picker mat-label')?.textContent).toBe('Responsable');
      expect(el.querySelector<HTMLInputElement>('qos-user-picker input')?.placeholder).toBe('À choisir');
      expect(labels()).toEqual(expected);
      expect(el.querySelector('.attach')?.textContent?.trim()).toBe('Joindre documents');
      expect(el.querySelector('.submit')?.textContent?.trim()).toBe('Enregistrer');
    });

    it(`lie chaque libellé de la phase ${phase} à son champ`, () => {
      show({ phase });
      el.querySelectorAll<HTMLLabelElement>('label[for]').forEach(l =>
        expect(el.querySelector('#' + l.htmlFor)).withContext(l.htmlFor).not.toBeNull());
      el.querySelectorAll<HTMLInputElement>('input:not([type=file]), select, textarea').forEach(f =>
        expect(!!f.labels?.length || f.hasAttribute('aria-label')).withContext(f.id).toBeTrue());
    });
  }

  it('pose le focus sur le titre à l\'ouverture', () => {
    show();
    expect(document.activeElement).toBe(el.querySelector('h2'));
  });

  // --- enregistrement --------------------------------------------------------------

  it('enregistre la saisie complète d\'une étape PLAN, statut compris', () => {
    show();
    const saved = { ...STEP, status: 'DONE' as const, mainCause: 'Pièce bridée' };
    pdca.updateStep.and.returnValue(of(saved));
    const emitted = jasmine.createSpy('saved');
    panel.saved.subscribe(emitted);

    type('#pdca-step-status', 'DONE');
    type('#pdca-step-cause', '  Pièce bridée ');
    type('#pdca-step-due', '2027-01-15');
    panel.form.controls.assigneeId.setValue(STUB_PERSON.accountId);
    expect(panel.dirty).toBeTrue();
    submit();

    expect(pdca.updateStep).toHaveBeenCalledOnceWith('c1', 's1', {
      status: 'DONE', assigneeId: STUB_PERSON.accountId, dueDate: '2027-01-15',
      mainCause: 'Pièce bridée', comments: null
    });
    expect(emitted).toHaveBeenCalledOnceWith(saved);
    expect(panel.dirty).toBeFalse();
    expect(panel.saving).toBeFalse();
  });

  it('envoie null pour ce qu\'on a vidé : le moteur l\'efface', () => {
    show({ assigneeId: STUB_PERSON.accountId, dueDate: '2027-01-15', mainCause: 'Ancienne cause', comments: 'Note' });
    pdca.updateStep.and.returnValue(of(STEP));

    type('#pdca-step-cause', '');
    type('#pdca-step-due', '');
    el.querySelector<HTMLButtonElement>('[data-test=user-picker-clear]')!.click();
    submit();

    expect(pdca.updateStep.calls.mostRecent().args[2]).toEqual({
      status: 'PENDING', assigneeId: null, dueDate: null, mainCause: null, comments: 'Note'
    });
  });

  it('enregistre l\'action et sa date en DO', () => {
    show({ phase: 'DO' });
    pdca.updateStep.and.returnValue(of({ ...STEP, phase: 'DO' as const }));
    type('#pdca-step-action', 'Détrompeur posé');
    type('#pdca-step-implemented', '2027-01-20');
    submit();
    expect(pdca.updateStep.calls.mostRecent().args[2]).toEqual({
      status: 'PENDING', assigneeId: null, dueDate: null,
      actionTaken: 'Détrompeur posé', implementedOn: '2027-01-20'
    });
  });

  it('enregistre la décision et la suite en ACT', () => {
    show({ phase: 'ACT' });
    pdca.updateStep.and.returnValue(of({ ...STEP, phase: 'ACT' as const }));
    type('#pdca-step-decision', 'ADJUST');
    type('#pdca-step-follow-up', 'Former les régleurs');
    submit();
    expect(pdca.updateStep.calls.mostRecent().args[2]).toEqual({
      status: 'PENDING', assigneeId: null, dueDate: null,
      actDecision: 'ADJUST', followUp: 'Former les régleurs'
    });
  });

  it('efface aussi l\'action, la date et la décision qu\'on a vidées', () => {
    pdca.updateStep.and.returnValue(of(STEP));
    show({ phase: 'DO', actionTaken: 'Posé', implementedOn: '2027-01-20' });
    type('#pdca-step-action', '');
    type('#pdca-step-implemented', '');
    submit();
    expect(pdca.updateStep.calls.mostRecent().args[2]).toEqual({
      status: 'PENDING', assigneeId: null, dueDate: null, actionTaken: null, implementedOn: null
    });
    fixture.destroy();

    show({ phase: 'ACT', actDecision: 'ADJUST', followUp: 'Former' });
    type('#pdca-step-decision', '');
    type('#pdca-step-follow-up', '');
    submit();
    expect(pdca.updateStep.calls.mostRecent().args[2]).toEqual({
      status: 'PENDING', assigneeId: null, dueDate: null, actDecision: null, followUp: null
    });
  });

  it('efface les mesures qu\'on a vidées', () => {
    show({ phase: 'CHECK', baselineValue: 1.4, targetValue: 1, measuredValue: 1, measureUnit: '%', comments: 'Note' });
    pdca.updateStep.and.returnValue(of({ ...STEP, phase: 'CHECK' as const }));
    for (const field of ['[data-test=baseline]', '[data-test=target]', '[data-test=unit]',
      '#pdca-step-measured', '#pdca-step-comments']) { type(field, ''); }
    submit();
    expect(pdca.updateStep.calls.mostRecent().args[2]).toEqual({
      status: 'PENDING', assigneeId: null, dueDate: null,
      baselineValue: null, targetValue: null, measuredValue: null, measureUnit: null, comments: null
    });
  });

  it('garde la saisie et dit pourquoi quand l\'enregistrement échoue', () => {
    show();
    pdca.updateStep.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 500, error: { detail: 'org.hibernate.LazyInitializationException' }
    })));
    type('#pdca-step-cause', 'Pièce bridée');
    submit();

    const alert = el.querySelector('[role=alert]')!.textContent!;
    expect(alert).toContain('Votre saisie est conservée.');
    expect(alert).not.toContain('hibernate');
    expect(el.querySelector<HTMLTextAreaElement>('#pdca-step-cause')!.value).toBe('Pièce bridée');
    expect(panel.dirty).toBeTrue();
  });

  it('n\'envoie qu\'une fois tant que l\'enregistrement est en vol', () => {
    show();
    pdca.updateStep.and.returnValue(new Subject<PdcaStepResponse>());
    submit();
    submit();
    expect(pdca.updateStep).toHaveBeenCalledTimes(1);
    expect(el.querySelector<HTMLFieldSetElement>('fieldset')!.disabled).toBeTrue();
  });

  it('une réponse tardive n\'écrase pas l\'étape ouverte entre-temps', () => {
    show();
    const answers = [new Subject<PdcaStepResponse>(), new Subject<PdcaStepResponse>()];
    pdca.updateStep.and.returnValues(...answers);
    submit();
    setInput('step', { ...STEP, id: 's2', title: 'Autre étape' });
    type('#pdca-step-cause', 'Cause de la seconde');
    answers[0].next({ ...STEP, mainCause: 'Cause de la première' });
    answers[0].complete();
    fixture.detectChanges();
    expect(panel.form.controls.mainCause.value).toBe('Cause de la seconde');

    panel.save();
    setInput('step', { ...STEP, id: 's3' });
    answers[1].error(new HttpErrorResponse({ status: 500 }));
    expect(panel.error).toBeNull();
  });

  // --- mesure ------------------------------------------------------------------------

  it('met le résultat à jour à la saisie, virgule ou point, à la baisse comme à la hausse', () => {
    show({ phase: 'CHECK', result: 'PENDING' });
    expect(result()).toBe('Résultat : en attente de mesure');

    type('[data-test=baseline]', '1,4');
    type('[data-test=target]', '1.0');
    type('#pdca-step-measured', '1,1');
    expect(result()).toBe('Résultat : non atteint');
    type('#pdca-step-measured', '1,0');
    expect(result()).toBe('Résultat : atteint');

    type('[data-test=baseline]', '80');
    type('[data-test=target]', '90');
    type('#pdca-step-measured', '89');
    expect(result()).toBe('Résultat : non atteint');
    type('#pdca-step-measured', '90');
    expect(result()).toBe('Résultat : atteint');
  });

  it('envoie des nombres, puis affiche le verdict du moteur', () => {
    show({ phase: 'CHECK', result: 'PENDING' });
    pdca.updateStep.and.returnValue(of({
      ...STEP, phase: 'CHECK' as const, baselineValue: 1.4, targetValue: 1, measuredValue: 1, measureUnit: '%',
      result: 'NOT_REACHED' as const
    }));
    type('[data-test=baseline]', '1,4');
    type('[data-test=target]', '1');
    type('[data-test=unit]', '%');
    type('#pdca-step-measured', '1');
    type('#pdca-step-comments', 'Six semaines');
    submit();

    expect(pdca.updateStep.calls.mostRecent().args[2]).toEqual({
      status: 'PENDING', assigneeId: null, dueDate: null,
      baselineValue: 1.4, targetValue: 1, measuredValue: 1, measureUnit: '%', comments: 'Six semaines'
    });
    expect(result()).toBe('Résultat : non atteint');
    expect(el.querySelector<HTMLInputElement>('[data-test=baseline]')!.value).toBe('1,4');
  });

  it('refuse une mesure illisible sans rien envoyer', () => {
    show({ phase: 'CHECK' });
    type('#pdca-step-measured', 'beaucoup');
    expect(el.querySelector('#pdca-step-measure-error')).not.toBeNull();
    expect(result()).toBe('Résultat : en attente de mesure');
    submit();
    expect(pdca.updateStep).not.toHaveBeenCalled();
    expect(el.querySelector('[role=alert]')).not.toBeNull();
  });

  it('rappelle l\'unité dans le champ à saisir', () => {
    show({ phase: 'CHECK' });
    const measured = el.querySelector<HTMLInputElement>('#pdca-step-measured')!;
    expect(measured.placeholder).toBe('À saisir');
    type('[data-test=unit]', '%');
    expect(measured.placeholder).toBe('À saisir (%)');
  });

  // --- changement d'étape, rechargement, lecture seule ---------------------------------

  it('un rechargement de la fiche n\'écrase pas une saisie en cours', () => {
    show();
    type('#pdca-step-cause', 'En cours de frappe');
    setInput('step', { ...STEP, updatedAt: '2026-07-02T00:00:00Z' });
    expect(panel.form.controls.mainCause.value).toBe('En cours de frappe');
  });

  it('repart de l\'étape suivante quand on en change', () => {
    show();
    type('#pdca-step-cause', 'Abandonnée');
    setInput('step', { ...STEP, id: 's2', mainCause: 'Celle de s2' });
    expect(panel.form.controls.mainCause.value).toBe('Celle de s2');
    expect(panel.dirty).toBeFalse();
  });

  it('un cycle clos se lit sans se modifier', () => {
    show({ assigneeId: STUB_PERSON.accountId, mainCause: 'Pièce bridée' }, { readOnly: true, evidences: [EVIDENCE] });
    expect(el.querySelector('.submit')).toBeNull();
    expect(el.querySelector('.attach')).toBeNull();
    expect(el.querySelector('.docs .icon-btn')).toBeNull();
    expect(el.querySelector('.docs a')).not.toBeNull();
    expect(el.querySelector('qos-person-name')?.textContent).toContain('Amina Dridi');
    expect(el.querySelector('qos-user-picker')).toBeNull();
    el.querySelectorAll<HTMLInputElement>('select, textarea, input').forEach(f =>
      expect(f.disabled).withContext(f.id).toBeTrue());
    panel.save();
    expect(pdca.updateStep).not.toHaveBeenCalled();
  });

  it('un cycle clos sans responsable le montre vide', () => {
    show({}, { readOnly: true });
    expect(el.querySelector('.field__value')?.textContent?.trim()).toBe('—');
  });

  it('demande à être fermé, sans se fermer lui-même', () => {
    show();
    const closed = jasmine.createSpy('closed');
    panel.closed.subscribe(closed);
    el.querySelector<HTMLButtonElement>('.panel__head .icon-btn')!.click();
    expect(closed).toHaveBeenCalledTimes(1);
  });

  it('un changement sans rapport avec l\'étape ne touche pas la saisie', () => {
    show();
    type('#pdca-step-cause', 'En cours');
    panel.ngOnChanges({ evidences: new SimpleChange([], [EVIDENCE], false) });
    expect(panel.form.controls.mainCause.value).toBe('En cours');
  });

  // --- documents -----------------------------------------------------------------------

  it('ouvre le sélecteur de fichiers, remis à zéro', () => {
    show();
    const input = document.createElement('input');
    const click = spyOn(input, 'click');
    panel.pickFiles(input);
    expect(click).toHaveBeenCalled();
    panel.attaching = true;
    panel.pickFiles(input);
    expect(click).toHaveBeenCalledTimes(1);
  });

  it('verse plusieurs documents l\'un après l\'autre, puis fait relire la liste', () => {
    show({}, { evidences: [EVIDENCE, EVIDENCE, EVIDENCE] });
    pdca.uploadStepEvidence.and.returnValue(of(EVIDENCE));
    const changed = jasmine.createSpy('changed');
    panel.evidencesChanged.subscribe(changed);
    panel.onFilesSelected(files('a.pdf', 'b.pdf'));
    expect(pdca.uploadStepEvidence.calls.allArgs().map(a => a[2].name)).toEqual(['a.pdf', 'b.pdf']);
    expect(changed).toHaveBeenCalledTimes(1);
    expect(panel.attaching).toBeFalse();
  });

  it('refuse d\'aller au-delà de cinq documents, sans rien envoyer', () => {
    show({}, { evidences: [EVIDENCE, EVIDENCE, EVIDENCE, EVIDENCE] });
    panel.onFilesSelected(files('a.pdf', 'b.pdf'));
    expect(snack).toHaveBeenCalledWith(LIMIT, 'OK', { duration: 5000 });
    setInput('evidences', [EVIDENCE, EVIDENCE, EVIDENCE, EVIDENCE, EVIDENCE]);
    const input = document.createElement('input');
    const click = spyOn(input, 'click');
    panel.pickFiles(input);
    expect(click).not.toHaveBeenCalled();
    panel.onFilesSelected(files());
    panel.onFilesSelected(document.createElement('input'));
    expect(pdca.uploadStepEvidence).not.toHaveBeenCalled();
  });

  it('traduit chaque refus de dépôt en une phrase qui dit quoi corriger', () => {
    show();
    const expected: Array<[number, string]> = [
      [413, 'Pièce trop lourde — 10 Mo au maximum.'],
      [400, 'Format refusé — PDF, image, Word ou Excel, et le contenu doit correspondre au format annoncé.'],
      [409, LIMIT],
      [404, 'Cette étape n\'existe plus — recharge la fiche.'],
      [500, 'Erreur serveur — réessayez dans un instant.']
    ];
    for (const [status, message] of expected) {
      pdca.uploadStepEvidence.and.returnValue(throwError(() => new HttpErrorResponse({ status })));
      panel.onFilesSelected(files('a.pdf'));
      expect(snack.calls.mostRecent().args[0]).toBe(message);
      expect(panel.attaching).toBeFalse();
    }
  });

  it('annonce le stockage coupé, au chargement comme au dépôt', () => {
    show({}, { storageDisabled: true });
    expect(el.querySelector('.panel__note')?.textContent).toContain('stockage des pièces jointes est désactivé');
    expect(el.querySelector('.attach')).toBeNull();
    fixture.destroy();

    show();
    pdca.uploadStepEvidence.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 503, error: { type: 'https://qualitos.io/errors/storage-disabled' }
    })));
    panel.onFilesSelected(files('a.pdf'));
    fixture.detectChanges();
    expect(el.querySelector('.attach')).toBeNull();
    expect(snack).not.toHaveBeenCalled();
  });

  it('retire un document après confirmation seulement', () => {
    show({}, { evidences: [EVIDENCE, { ...EVIDENCE, id: 'e2', originalFilename: undefined, url: undefined }] });
    const buttons = el.querySelectorAll<HTMLButtonElement>('.docs .icon-btn');
    expect(buttons[0].getAttribute('aria-label')).toBe('Retirer le document : releve.pdf');
    expect(buttons[1].getAttribute('aria-label')).toBe('Retirer le document : e2');
    const answer = new Subject<boolean>();
    const open = spyOn(TestBed.inject(MatDialog), 'open').and.returnValue({ afterClosed: () => answer } as never);
    pdca.deleteStepEvidence.and.returnValue(of(void 0));
    const changed = jasmine.createSpy('changed');
    panel.evidencesChanged.subscribe(changed);

    buttons[0].click();
    answer.next(false);
    expect(pdca.deleteStepEvidence).not.toHaveBeenCalled();
    answer.next(true);
    expect(pdca.deleteStepEvidence).toHaveBeenCalledOnceWith('c1', 's1', 'e1');
    expect(changed).toHaveBeenCalledTimes(1);

    panel.attaching = true;
    panel.removeEvidence(EVIDENCE);
    expect(open).toHaveBeenCalledTimes(1);
  });

  it('dit l\'échec d\'un retrait sans détail technique', () => {
    show({}, { evidences: [EVIDENCE] });
    spyOn(TestBed.inject(MatDialog), 'open').and.returnValue({ afterClosed: () => of(true) } as never);
    pdca.deleteStepEvidence.and.returnValue(throwError(() => new HttpErrorResponse({
      status: 500, error: { detail: 'org.hibernate.X' }
    })));
    panel.removeEvidence(EVIDENCE);
    expect(snack.calls.mostRecent().args[0]).toBe('Erreur serveur — réessayez dans un instant.');
    expect(panel.attaching).toBeFalse();
  });

  it('choisit une icône par famille de document', () => {
    show();
    expect(panel.icon('application/pdf')).toBe('picture_as_pdf');
    expect(panel.icon('image/png')).toBe('image');
    expect(panel.icon('application/vnd.openxmlformats-officedocument.spreadsheetml.sheet')).toBe('table_chart');
    expect(panel.icon('application/vnd.openxmlformats-officedocument.wordprocessingml.document')).toBe('description');
    expect(panel.icon('application/octet-stream')).toBe('attach_file');
  });
});
