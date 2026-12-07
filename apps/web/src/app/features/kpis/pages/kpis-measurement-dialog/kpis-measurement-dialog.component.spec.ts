import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { AuthService, AuthUser } from '../../../../core/auth/auth.service';
import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { KpisService } from '../../kpis.service';
import { MeasurementResponse } from '../../kpis.types';
import {
  KpisMeasurementDialogComponent, KpisMeasurementDialogData
} from './kpis-measurement-dialog.component';

describe('KpisMeasurementDialogComponent', () => {
  let fixture: ComponentFixture<KpisMeasurementDialogComponent>;
  let component: KpisMeasurementDialogComponent;
  let svc: jasmine.SpyObj<KpisService>;
  let dialogRef: jasmine.SpyObj<MatDialogRef<KpisMeasurementDialogComponent>>;
  let snack: jasmine.SpyObj<MatSnackBar>;
  let session: AuthUser | null;

  const recorded: MeasurementResponse = {
    id: 'mes-1', tenantId: 't1', kpiId: 'kpi-1',
    periodStart: '2026-07-01T00:00:00.000Z', periodEnd: '2026-07-31T00:00:00.000Z',
    value: 96.2, unit: '%', source: 'MANUAL', health: 'OK',
    createdAt: '2026-08-01T00:00:00Z'
  };

  async function setup(data: KpisMeasurementDialogData): Promise<void> {
    TestBed.resetTestingModule();
    svc = jasmine.createSpyObj<KpisService>('KpisService', ['record']);
    svc.record.and.returnValue(of(recorded));
    dialogRef = jasmine.createSpyObj<MatDialogRef<KpisMeasurementDialogComponent>>('MatDialogRef', ['close']);
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);

    await TestBed.configureTestingModule({
      declarations: [KpisMeasurementDialogComponent],
      imports: [SharedModule, UiModule, NoopAnimationsModule],
      providers: [
        { provide: KpisService, useValue: svc },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MatSnackBar, useValue: snack },
        { provide: AuthService, useValue: { snapshot: () => session } },
        { provide: MAT_DIALOG_DATA, useValue: data }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(KpisMeasurementDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  beforeEach(() => {
    session = { userId: 'u1', tenantId: 't1', displayName: 'Demo', roles: ['quality_manager'] };
  });

  it('pré-remplit l’unité du KPI mesuré et la source MANUAL', async () => {
    await setup({ kpiId: 'kpi-1', defaultUnit: '%' });
    const v = component.form.getRawValue();
    expect(v.unit).toBe('%');
    expect(v.source).toBe('MANUAL');
    expect(component.sources).toEqual(['MANUAL', 'COMPUTED', 'IMPORT', 'IOT_AGGREGATED']);
  });

  /**
   * UNE PÉRIODE SE BORNE À LA JOURNÉE. Le champ réclamait une heure qu'aucune
   * mesure ne porte : un relevé couvre un mois, une semaine ou un jour, jamais
   * de 14 h 30 à 14 h 30. On la saisissait pour rien, et elle se relisait
   * ensuite partout où la période s'affiche.
   */
  it('ne demande que le jour aux deux bornes de la période', async () => {
    await setup({ kpiId: 'kpi-1' });
    const champs = Array.from(
      (fixture.nativeElement as HTMLElement)
        .querySelectorAll<HTMLInputElement>('input[formControlName^="period"]'));

    expect(champs.length).toBe(2);
    champs.forEach(c => expect(c.getAttribute('type')).toBe('date'));
  });

  /**
   * LE JOUR SAISI VAUT MINUIT UTC, et non minuit local.
   *
   * <p>Minuit local faisait basculer le relevé dans le mois précédent pour qui
   * travaille à l'est de Greenwich : en heure d'été française, le 1er juillet
   * partait à `2026-06-30T22:00Z`, le serveur le rangeait dans le seau de juin
   * (découpage en UTC), et la revue d'objectifs affichait « la valeur du mois
   * d'avant ».
   *
   * <p>L'attendu est une valeur LITTÉRALE, et non la formule du code : le
   * recalculer avec l'expression testée ferait passer le banc dans tous les
   * fuseaux, y compris celui qui portait le défaut.
   */
  it('envoie le jour saisi à minuit UTC, quel que soit le fuseau', async () => {
    await setup({ kpiId: 'kpi-1' });
    component.form.patchValue({
      periodStart: '2026-07-01', periodEnd: '2026-07-31', value: 96.2
    });
    component.submit();

    const body = svc.record.calls.mostRecent().args[1];
    expect(body.periodStart).toBe('2026-07-01T00:00:00.000Z');
    expect(body.periodEnd).toBe('2026-07-31T00:00:00.000Z');
  });

  it('laisse l’unité vide quand le KPI n’en définit aucune', async () => {
    await setup({ kpiId: 'kpi-1' });
    expect(component.form.getRawValue().unit).toBe('');
  });

  it('refuse l’envoi tant que période et valeur ne sont pas saisies', async () => {
    await setup({ kpiId: 'kpi-1', defaultUnit: '%' });
    component.submit();
    expect(svc.record).not.toHaveBeenCalled();
    expect(component.form.controls.value.touched).toBeTrue();
  });

  it('refuse une période dont la fin précède le début', async () => {
    await setup({ kpiId: 'kpi-1', defaultUnit: '%' });
    component.form.patchValue({
      periodStart: '2026-07-31', periodEnd: '2026-07-01', value: 96.2
    });
    component.submit();
    expect(svc.record).not.toHaveBeenCalled();
    expect(snack.open).toHaveBeenCalled();
    expect(component.submitting).toBeFalse();
  });

  it('accepte une période instantanée (début = fin)', async () => {
    await setup({ kpiId: 'kpi-1', defaultUnit: '%' });
    component.form.patchValue({
      periodStart: '2026-07-01', periodEnd: '2026-07-01', value: 10
    });
    component.submit();
    expect(svc.record).toHaveBeenCalled();
  });

  it('accepte la valeur 0, qui est une mesure légitime', async () => {
    await setup({ kpiId: 'kpi-1', defaultUnit: '%' });
    component.form.patchValue({
      periodStart: '2026-07-01', periodEnd: '2026-07-31', value: 0
    });
    component.submit();
    expect(svc.record).toHaveBeenCalled();
    expect(svc.record.calls.mostRecent().args[1].value).toBe(0);
  });

  it('normalise la période en ISO, trace l’auteur du JWT et omet les champs vides', async () => {
    await setup({ kpiId: 'kpi-1', defaultUnit: '%' });
    component.form.patchValue({
      periodStart: '2026-07-01', periodEnd: '2026-07-31',
      value: 96.2, unit: '  %  ', source: 'IOT_AGGREGATED', notes: '   '
    });
    component.submit();

    const [kpiId, body] = svc.record.calls.mostRecent().args;
    expect(kpiId).toBe('kpi-1');
    expect(body.periodStart).toBe('2026-07-01T00:00:00.000Z');
    expect(body.periodEnd).toBe('2026-07-31T00:00:00.000Z');
    expect(body.value).toBe(96.2);
    expect(body.unit).toBe('%');
    expect(body.source).toBe('IOT_AGGREGATED');
    expect(body.recordedByUserId).toBe('u1');
    expect(body.notes).toBeUndefined();
    expect(dialogRef.close).toHaveBeenCalledWith(recorded);
  });

  it('enregistre sans auteur quand la session a expiré, le serveur restant maître', async () => {
    session = null;
    await setup({ kpiId: 'kpi-1' });
    component.form.patchValue({
      periodStart: '2026-07-01', periodEnd: '2026-07-31', value: 1
    });
    component.submit();
    expect(svc.record.calls.mostRecent().args[1].recordedByUserId).toBeUndefined();
  });

  it('garde le dialogue ouvert quand le serveur refuse la mesure', async () => {
    await setup({ kpiId: 'kpi-1', defaultUnit: '%' });
    svc.record.and.returnValue(throwError(() => ({ status: 422 })));
    component.form.patchValue({
      periodStart: '2026-07-01', periodEnd: '2026-07-31', value: 96.2
    });
    component.submit();
    expect(snack.open)
      .toHaveBeenCalledWith('Données refusées par le serveur.', 'OK', { duration: 4000 });
    expect(dialogRef.close).not.toHaveBeenCalled();
    expect(component.submitting).toBeFalse();
  });

  it('ferme sans rien envoyer à l’annulation', async () => {
    await setup({ kpiId: 'kpi-1' });
    component.cancel();
    expect(dialogRef.close).toHaveBeenCalledWith();
    expect(svc.record).not.toHaveBeenCalled();
  });

  // ---------- une periode ne commence pas demain ----------

  /**
   * LE DEFAUT CORRIGE : le champ acceptait n'importe quel jour a venir. On
   * enregistrait un releve de janvier prochain, et il entrait dans les series,
   * les objectifs et les cartes de controle comme une mesure PRISE -- alors que
   * rien n'avait ete mesure. Une faute de frappe sur l'annee suffisait.
   */
  it('BORNE LE CHAMP A AUJOURD HUI, dans le selecteur de date lui-meme', async () => {
    await setup({ kpiId: 'kpi-1' });

    const champ = (fixture.nativeElement as HTMLElement)
      .querySelector('[data-test="debut-periode"]') as HTMLInputElement;
    expect(champ.max).toBe(component.aujourdhui);
  });

  /**
   * DEMAIN SE CALCULE DANS LE MEME FUSEAU QUE LA BORNE.
   *
   * <p>`toISOString()` rend un jour UTC, et la borne est le jour LOCAL : a
   * l'est de Greenwich, juste apres minuit, « demain » en UTC valait
   * aujourd'hui en local et le banc tombait selon l'heure a laquelle il
   * tournait. On decale le champ de la meme facon que le composant, en jour
   * civil local.
   */
  function jourLocal(decalage: number): string {
    const d = new Date();
    d.setDate(d.getDate() + decalage);
    const mois = `${d.getMonth() + 1}`.padStart(2, '0');
    const jour = `${d.getDate()}`.padStart(2, '0');
    return `${d.getFullYear()}-${mois}-${jour}`;
  }

  it('refuse un debut de periode a venir, et le dit au champ', async () => {
    await setup({ kpiId: 'kpi-1' });

    component.form.patchValue({ periodStart: jourLocal(1) });

    expect(component.form.controls.periodStart.hasError('future')).toBeTrue();
    expect(component.form.invalid)
      .withContext('le bouton « Enregistrer » suit la validite du formulaire')
      .toBeTrue();
  });

  /**
   * LE MESSAGE D'ERREUR NE DOIT RECOUVRIR AUCUN CHAMP. Material lui reserve une
   * bande de 20 px et l'y positionne en ABSOLU ; celui-ci passe sur deux lignes
   * dans une demi-colonne, sortait de cette bande et recouvrait l'etiquette
   * « Valeur » de la rangee suivante. `subscriptSizing="dynamic"` le remet dans
   * le flux, ce que Material marque d'une classe sur le champ : c'est elle que
   * ce banc tient, la geometrie ne se mesurant pas ici.
   */
  it('loge le message d erreur dans le flux, sans recouvrir la rangee suivante', async () => {
    await setup({ kpiId: 'kpi-1' });

    const bande = (fixture.nativeElement as HTMLElement).querySelector(
      '[data-test="debut-periode-champ"] .mat-mdc-form-field-subscript-wrapper')!;

    expect(bande.classList.contains('mat-mdc-form-field-subscript-dynamic-size'))
      .withContext('sans cette classe, le message reste en absolu dans 20 px')
      .toBeTrue();
  });

  it('AUJOURD HUI PASSE : la borne est inclusive, on releve le jour meme', async () => {
    await setup({ kpiId: 'kpi-1' });

    component.form.patchValue({ periodStart: component.aujourdhui });

    expect(component.form.controls.periodStart.hasError('future')).toBeFalse();
  });

  it('et le serveur n est pas appele, meme si la validite est contournee', async () => {
    await setup({ kpiId: 'kpi-1' });
    // Un champ `type="date"` se contourne a la frappe sur certains navigateurs :
    // on simule exactement cela, formulaire rendu valide de force.
    component.form.patchValue({
      periodStart: jourLocal(1),
      periodEnd: jourLocal(1),
      value: 12
    });
    component.form.controls.periodStart.setErrors(null);

    component.submit();

    expect(svc.record).not.toHaveBeenCalled();
    expect(snack.open).toHaveBeenCalled();
  });

  it('un debut de periode passe laisse passer l enregistrement', async () => {
    await setup({ kpiId: 'kpi-1' });
    component.form.patchValue({
      periodStart: '2026-07-01', periodEnd: '2026-07-31', value: 96.2
    });

    component.submit();

    expect(svc.record).toHaveBeenCalled();
  });
});
