import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA } from '@angular/material/dialog';
import { Subject, of, throwError } from 'rxjs';

import { GenerationWaitExceeded } from '../../procedures-ia.service';
import { ProcedureView } from '../../procedures-ia.types';
import { options, view } from '../../testing/procedure-fixture';
import { ServiceSpy, authSpy, configureProcedureTestBed, serviceSpy } from '../../testing/procedure-testbed';
import { PRINT_BODY_CLASS, ProcedureWindowComponent, ProcedureWindowData } from './procedure-window.component';

describe('ProcedureWindowComponent', () => {
  let svc: ServiceSpy;
  let fixture: ComponentFixture<ProcedureWindowComponent>;
  let comp: ProcedureWindowComponent;

  function setup(data: ProcedureWindowData | null = { procedureId: null }): void {
    configureProcedureTestBed(svc, authSpy(), [{ provide: MAT_DIALOG_DATA, useValue: data }]);
    fixture = TestBed.createComponent(ProcedureWindowComponent);
    comp = fixture.componentInstance;
    fixture.detectChanges();
  }

  function text(): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  beforeEach(() => {
    svc = serviceSpy();
  });

  afterEach(() => document.body.classList.remove(PRINT_BODY_CLASS));

  it('pose les valeurs par défaut de la maquette et exige catégorie et sous-catégorie', () => {
    setup();
    const v = comp.form.getRawValue();
    expect(v.pilotFunction).toBe('RQ');
    expect(v.detail).toBe('STANDARD');
    expect(v.sector).toBe('ALL');
    expect(v.language).toBe('fr');
    expect(comp.form.controls.subcategory.disabled).toBeTrue();
    expect(comp.canGenerate).toBeFalse();
    expect(comp.hint).toBe('Catégorie et sous-catégorie sont obligatoires.');
    expect(comp.subPlaceholder).toBe('— Choisissez d’abord une catégorie —');
    expect(comp.modeLabel).toBe('IA');
    expect(text()).toContain('Votre procédure apparaîtra ici');
  });

  it('la catégorie ouvre la sous-catégorie et fixe le type', () => {
    setup();
    comp.form.controls.category.setValue('QUA');
    expect(comp.form.controls.subcategory.enabled).toBeTrue();
    expect(comp.form.controls.type.value).toBe('SUPPORT');
    expect(comp.subPlaceholder).toBe('— Choisir une sous-catégorie —');
    comp.form.controls.category.setValue('');
    expect(comp.form.controls.subcategory.disabled).toBeTrue();
  });

  it('génère avec les CODES des listes, puis affiche le document', () => {
    svc.draftWithAi.and.returnValue(of(view()));
    setup();
    comp.form.controls.organisation.setValue('  Acme  ');
    comp.form.controls.category.setValue('QUA');
    comp.form.controls.subcategory.setValue('QUA-1');
    comp.toggleRef('ISO14001');
    comp.toggleRef('ISO9001');
    comp.toggleRef('ISO14001');
    expect(comp.isRef('ISO9001')).toBeTrue();
    expect(comp.hint).toBe('L’IA propose, vous décidez : le résultat est un brouillon.');
    comp.generate();
    expect(svc.generate).not.toHaveBeenCalled();
    expect(svc.draftWithAi).toHaveBeenCalledWith(jasmine.objectContaining({
      organisation: 'Acme', category: 'QUA', subcategory: 'QUA-1', type: 'SUPPORT', detail: 'STANDARD',
      referentials: ['ISO9001'], mode: 'AI', redacteurAccountId: null
    }));
    expect(comp.state).toBe('ready');
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('qos-procedure-editor')).not.toBeNull();
  });

  it('envoie la langue choisie, et prévient que le modèle local n’existe qu’en français', () => {
    svc.draftWithAi.and.returnValue(throwError(() => ({ status: 502 })));
    setup();
    comp.form.controls.category.setValue('QUA');
    comp.form.controls.subcategory.setValue('QUA-1');
    comp.form.controls.language.setValue('en');
    comp.generate();
    fixture.detectChanges();
    expect(svc.draftWithAi).toHaveBeenCalledWith(jasmine.objectContaining({ language: 'en' }));
    expect(text()).toContain('Le modèle local n’existe qu’en français.');

    comp.form.controls.language.setValue('fr');
    fixture.detectChanges();
    expect(text()).not.toContain('Le modèle local n’existe qu’en français.');
  });

  it('rouvre une procédure dans sa langue', () => {
    const v = view();
    svc.get.and.returnValue(of({ ...v, criteria: { ...v.criteria, language: 'de' } }));
    setup({ procedureId: 'p1' });
    expect(comp.form.controls.language.value).toBe('de');
  });

  it('ne génère rien tant que les critères manquent', () => {
    setup();
    comp.generate();
    expect(svc.generate).not.toHaveBeenCalled();
    expect(svc.draftWithAi).not.toHaveBeenCalled();
  });

  it('propose le modèle local après un échec de l’IA', () => {
    svc.draftWithAi.and.returnValue(throwError(() => ({ status: 503 })));
    setup();
    comp.form.controls.category.setValue('QUA');
    comp.form.controls.subcategory.setValue('QUA-1');
    comp.generate('AI');
    expect(comp.state).toBe('error');
    expect(comp.error).toBe('Erreur serveur — réessayez dans un instant.');
    fixture.detectChanges();
    expect(text()).toContain('Utiliser le modèle local à la place');
    svc.generate.and.returnValue(of(view({ mode: 'LOCAL' })));
    comp.generate('LOCAL');
    expect(svc.draftWithAi).toHaveBeenCalledTimes(1);
    expect(svc.generate.calls.mostRecent().args[0].mode).toBe('LOCAL');
    expect(comp.modeLabel).toBe('Modèle local');
  });

  it('« Annuler » abandonne la génération en cours', () => {
    const pending = new Subject<ProcedureView>();
    svc.draftWithAi.and.returnValue(pending);
    setup();
    comp.form.controls.category.setValue('QUA');
    comp.form.controls.subcategory.setValue('QUA-1');
    comp.generate();
    expect(comp.state).toBe('generating');
    expect(comp.loadingText).toBe('L’IA rédige votre procédure…');
    fixture.detectChanges();
    const live = fixture.nativeElement.querySelector('.procia-load') as HTMLElement;
    expect(live.getAttribute('aria-live')).toBe('polite');
    expect(live.textContent).toContain('Rédaction en cours…');
    expect(live.textContent).toContain('« Procédures en cours »');
    expect(comp.canGenerate).toBeFalse();
    comp.cancel();
    expect(pending.observed).toBeFalse();
    expect(comp.error).toBe('Génération annulée.');
    expect(comp.busy).toBeFalse();
  });

  it('fermer la fenêtre cesse d’attendre la rédaction, sans rien casser', () => {
    const pending = new Subject<ProcedureView>();
    svc.draftWithAi.and.returnValue(pending);
    setup();
    comp.form.controls.category.setValue('QUA');
    comp.form.controls.subcategory.setValue('QUA-1');
    comp.generate();
    expect(pending.observed).toBeTrue();
    fixture.destroy();
    expect(pending.observed).toBeFalse();
  });

  it('dit que la rédaction se poursuit quand l’attente dépasse son plafond', () => {
    svc.draftWithAi.and.returnValue(throwError(() => new GenerationWaitExceeded()));
    setup();
    comp.form.controls.category.setValue('QUA');
    comp.form.controls.subcategory.setValue('QUA-1');
    comp.generate();
    expect(comp.state).toBe('error');
    expect(comp.error).toContain('« Procédures en cours »');
    expect(comp.busy).toBeFalse();
    fixture.detectChanges();
    expect(text()).toContain('Utiliser le modèle local à la place');
  });

  it('rouvre une procédure et remet ses critères dans le formulaire', () => {
    svc.get.and.returnValue(of(view()));
    setup({ procedureId: 'proc-1' });
    expect(svc.get).toHaveBeenCalledWith('proc-1');
    expect(comp.state).toBe('ready');
    const v = comp.form.getRawValue();
    expect(v.category).toBe('QUA');
    expect(v.subcategory).toBe('QUA-1');
    expect(v.redacteur).toBe('acc-red');
    expect(v.context).toBe('Deux sites');
    expect(comp.isRef('ISO9001')).toBeTrue();
  });

  it('dit qu’une procédure est introuvable', () => {
    svc.get.and.returnValue(throwError(() => ({ status: 404 })));
    setup({ procedureId: 'x' });
    expect(comp.state).toBe('error');
    expect(comp.error).toBe('Procédure introuvable.');
    expect(comp.loadingText).toBe('Chargement de la procédure…');
  });

  it('signale des listes indisponibles', () => {
    svc.options.and.returnValue(throwError(() => ({ status: 500 })));
    setup();
    expect(comp.optionsError).toBe('Erreur serveur — réessayez dans un instant.');
    expect(comp.canGenerate).toBeFalse();
  });

  it('l’aperçu marque la page pour l’impression, et la fermeture l’efface', () => {
    setup();
    comp.setSolo(true);
    expect(document.body.classList.contains(PRINT_BODY_CLASS)).toBeTrue();
    fixture.detectChanges();
    expect(text()).toContain('Retour à l’édition');
    comp.setSolo(false);
    expect(document.body.classList.contains(PRINT_BODY_CLASS)).toBeFalse();
    comp.setSolo(true);
    fixture.destroy();
    expect(document.body.classList.contains(PRINT_BODY_CLASS)).toBeFalse();
  });

  it('suit la procédure rendue par l’éditeur', () => {
    setup();
    comp.onView(view({ mode: 'LOCAL' }));
    expect(comp.modeLabel).toBe('Modèle local');
    expect(options().categories.length).toBe(2);
  });
});
