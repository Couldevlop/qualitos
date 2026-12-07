import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';

import { SharedModule } from '../../../../shared/shared.module';
import { MatRadioModule } from '@angular/material/radio';
import {
  NcCloseDialogComponent, NcCloseDialogData, NcCloseDialogResult
} from './nc-close-dialog.component';

/**
 * CLORE UN ÉCART, C'EST AUSSI DIRE CE QU'IL A ENSEIGNÉ.
 *
 * <p>Un écart traité apprend quelque chose sur l'analyse des risques du
 * produit, et l'IATF 16949 en fait une exigence — toute non-conformité se
 * répercute sur la PFMEA et le plan de surveillance. La clôture ne demandait
 * rien : l'écart se refermait sans que personne n'ait eu à se prononcer.
 */
describe('NcCloseDialogComponent', () => {

  let fixture: ComponentFixture<NcCloseDialogComponent>;
  let component: NcCloseDialogComponent;
  let ref: jasmine.SpyObj<MatDialogRef<NcCloseDialogComponent, NcCloseDialogResult>>;

  async function monter(data: NcCloseDialogData): Promise<void> {
    ref = jasmine.createSpyObj<MatDialogRef<NcCloseDialogComponent, NcCloseDialogResult>>(
      'MatDialogRef', ['close']);
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      declarations: [NcCloseDialogComponent],
      imports: [SharedModule, ReactiveFormsModule, MatRadioModule, NoopAnimationsModule],
      providers: [
        { provide: MatDialogRef, useValue: ref },
        { provide: MAT_DIALOG_DATA, useValue: data }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(NcCloseDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  const ECART: NcCloseDialogData = { reference: 'Int-NC-2026-0044' };

  function hote(): HTMLElement {
    return fixture.nativeElement as HTMLElement;
  }

  /**
   * AUCUNE RÉPONSE N'EST PRÉSÉLECTIONNÉE.
   *
   * <p>Un « non » proposé d'avance serait coché par le seul effet du clic
   * suivant, et la fiche porterait une décision que personne n'a prise. Le
   * bouton reste donc éteint jusqu'à ce que les deux questions soient tranchées.
   */
  it('n’offre aucune réponse par défaut, et le bouton reste éteint', async () => {
    await monter(ECART);

    expect(component.form.controls.pfmeaImpacted.value).toBeNull();
    expect(component.form.controls.controlPlanImpacted.value).toBeNull();
    expect(component.form.invalid).toBeTrue();
    const bouton = hote().querySelector<HTMLButtonElement>('[data-test="nc-close-valider"]');
    expect(bouton?.disabled).toBeTrue();
  });

  /** Une seule des deux questions tranchée ne suffit pas : les deux sont dues. */
  it('exige les DEUX réponses', async () => {
    await monter(ECART);
    component.form.controls.pfmeaImpacted.setValue(false);
    fixture.detectChanges();

    expect(component.form.invalid).toBeTrue();
    component.form.controls.controlPlanImpacted.setValue(false);
    fixture.detectChanges();
    expect(component.form.valid).toBeTrue();
  });

  /**
   * « NON » EST UNE DÉCISION, et c'est elle qui est rendue — pas un vide. Elle
   * atteste qu'on a examiné l'analyse de risque et jugé qu'elle n'était pas en
   * cause ; c'est ce que l'auditeur vient lire quand le PFMEA n'a pas bougé.
   */
  it('rend « non, non » comme une décision', async () => {
    await monter(ECART);
    component.form.setValue({
      pfmeaImpacted: false, controlPlanImpacted: false,
      pfmeaUpdated: null, controlPlanUpdated: null
    });

    component.valider();

    // La mise à jour est OMISE, et non « non » : la question n'a pas été
    // posée, et un `false` se lirait comme un document non mis à jour.
    expect(ref.close).toHaveBeenCalledWith({
      pfmeaImpacted: false, controlPlanImpacted: false,
      pfmeaUpdated: undefined, controlPlanUpdated: undefined
    });
  });

  it('rend les deux « oui »', async () => {
    await monter(ECART);
    component.form.setValue({
      pfmeaImpacted: true, controlPlanImpacted: true,
      pfmeaUpdated: true, controlPlanUpdated: true
    });

    component.valider();

    expect(ref.close).toHaveBeenCalledWith({
      pfmeaImpacted: true, controlPlanImpacted: true,
      pfmeaUpdated: true, controlPlanUpdated: true
    });
  });

  /** Un formulaire incomplet ne rend rien, et montre ce qui manque. */
  it('ne rend rien tant qu’une question n’est pas tranchée', async () => {
    await monter(ECART);
    component.form.controls.pfmeaImpacted.setValue(true);

    component.valider();

    expect(ref.close).not.toHaveBeenCalled();
    fixture.detectChanges();
    expect(hote().querySelector('[data-test="nc-close-control-plan-requis"]')).not.toBeNull();
  });

  /**
   * CE QUE LA RÉPONSE ENGAGE SE DIT AVANT LE CLIC : découvrir au refus qu'une
   * mise à jour est exigée fait passer une règle pour une panne.
   *
   * <p>Mais le message ne paraît que s'il est VRAI. Il s'affichait sur le
   * simple « oui » de l'impact et annonçait un verrou qui ne se refermait pas :
   * répondre « oui » ne crée aucune proposition de révision, et la clôture
   * passait quand même (ADR 0149). C'est « non mis à jour » qui retient.
   */
  it('annonce le verrou quand le document est déclaré non mis à jour', async () => {
    await monter(ECART);
    expect(hote().querySelector('[data-test="nc-close-consequence"]')).toBeNull();

    component.form.controls.pfmeaImpacted.setValue(true);
    fixture.detectChanges();
    // L'impact seul n'annonce plus rien : rien ne retient encore.
    expect(component.exigeUneRevision()).toBeTrue();
    expect(hote().querySelector('[data-test="nc-close-consequence"]')).toBeNull();

    component.form.controls.pfmeaUpdated.setValue(false);
    fixture.detectChanges();

    expect(component.retientLaCloture()).toBeTrue();
    expect(hote().querySelector('[data-test="nc-close-consequence"]')).not.toBeNull();
  });

  /** Le plan de surveillance seul annonce le même verrou, par son propre geste. */
  it('annonce le verrou pour le plan de surveillance seul', async () => {
    await monter(ECART);
    component.form.controls.controlPlanImpacted.setValue(true);
    component.form.controls.controlPlanUpdated.setValue(false);
    fixture.detectChanges();

    expect(hote().querySelector('[data-test="nc-close-consequence"]')).not.toBeNull();
  });

  /**
   * LES RÉPONSES DÉJÀ DONNÉES SONT REPRISES : une clôture retenue par le verrou
   * qu'elles ont posé n'a pas à les redemander — et on voit ce qu'on avait dit,
   * pour pouvoir le corriger.
   */
  it('relit les réponses déjà données', async () => {
    await monter({ reference: 'Int-NC-2026-0044', pfmeaImpacted: true, controlPlanImpacted: false });

    expect(component.form.controls.pfmeaImpacted.value).toBeTrue();
    expect(component.form.controls.controlPlanImpacted.value).toBeFalse();
    expect(component.form.valid).toBeTrue();
  });

  /** La référence de l'écart est montrée : on clôt celui-là, pas un autre. */
  it('nomme l’écart qu’on va clore', async () => {
    await monter(ECART);

    expect(hote().textContent).toContain('Int-NC-2026-0044');
  });

  it('renonce sans rien rendre', async () => {
    await monter(ECART);

    component.annuler();

    expect(ref.close).toHaveBeenCalledWith();
  });

  /**
   * Chaque question porte sa propre légende : les deux documents se révisent
   * séparément, et un intitulé unique laisserait chercher lequel est en cause.
   */
  it('pose DEUX questions distinctes', async () => {
    await monter(ECART);

    expect(hote().querySelector('[data-test="nc-close-pfmea"]')).not.toBeNull();
    expect(hote().querySelector('[data-test="nc-close-control-plan"]')).not.toBeNull();
    expect(hote().querySelectorAll('fieldset.question').length).toBe(2);
  });

  // ---- La seconde question : le document a-t-il ete mis a jour ? -------------

  /**
   * ELLE NE SE POSE QUE SI L'IMPACT EST DECLARE : une question qu'on ne pose
   * pas n'a pas de reponse a donner, et l'afficher d'emblee ferait repondre
   * sur un document que l'ecart ne touche pas.
   */
  it('ne pose la question de la mise à jour qu’après un « oui »', async () => {
    await monter(ECART);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-test="nc-close-pfmea-maj"]')).toBeNull();

    component.form.controls.pfmeaImpacted.setValue(true);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-test="nc-close-pfmea-maj"]')).toBeTruthy();
  });

  /**
   * LE BOUTON RESTE ETEINT tant que la seconde question n'est pas tranchee :
   * clore sur un impact declare sans dire si le document a bouge est
   * exactement ce qu'on ferme.
   */
  it('n’autorise pas la clôture tant que la mise à jour n’est pas tranchée', async () => {
    await monter(ECART);
    component.form.setValue({
      pfmeaImpacted: true, controlPlanImpacted: false,
      pfmeaUpdated: null, controlPlanUpdated: null
    });

    expect(component.incomplet).toBeTrue();
    component.valider();
    expect(ref.close).not.toHaveBeenCalled();
  });

  /**
   * LE MESSAGE EN GRIS NE PARAIT QUE S'IL EST VRAI. Il s'affichait sur un
   * simple « oui » et annoncait une exigence qui ne s'appliquait pas : la
   * cloture passait quand meme.
   */
  it('n’annonce le verrou que sur un document déclaré non mis à jour', async () => {
    await monter(ECART);
    component.form.controls.pfmeaImpacted.setValue(true);
    component.form.controls.pfmeaUpdated.setValue(true);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[data-test="nc-close-consequence"]')).toBeNull();

    component.form.controls.pfmeaUpdated.setValue(false);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-test="nc-close-consequence"]')).toBeTruthy();
  });

  /** « Non mis a jour » part bien au serveur : c'est lui qui retient. */
  it('rend « impacté, non mis à jour »', async () => {
    await monter(ECART);
    component.form.setValue({
      pfmeaImpacted: true, controlPlanImpacted: false,
      pfmeaUpdated: false, controlPlanUpdated: null
    });

    component.valider();

    expect(ref.close).toHaveBeenCalledWith({
      pfmeaImpacted: true, controlPlanImpacted: false,
      pfmeaUpdated: false, controlPlanUpdated: undefined
    });
  });

  /**
   * REVENIR A « NON » EFFACE LA REPONSE : un « oui » reste en memoire partirait
   * sinon au serveur sur une question que l'ecart ne pose plus, et le rapport
   * 8D le lirait.
   */
  it('oublie la mise à jour quand on revient à « non impacté »', async () => {
    await monter(ECART);
    component.form.controls.pfmeaImpacted.setValue(true);
    component.form.controls.pfmeaUpdated.setValue(true);

    component.surImpact('pfmeaUpdated', false);

    expect(component.form.controls.pfmeaUpdated.value).toBeNull();
  });
});
