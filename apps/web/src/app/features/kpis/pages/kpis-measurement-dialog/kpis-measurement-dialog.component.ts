import { Component, Inject } from '@angular/core';
import { AbstractControl, FormBuilder, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { finalize } from 'rxjs/operators';

import { AuthService } from '../../../../core/auth/auth.service';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { KpisService } from '../../kpis.service';
import { MeasurementResponse, MeasurementSource } from '../../kpis.types';

/**
 * LE JOUR SAISI, À MINUIT UTC — et non à minuit local.
 *
 * <p>La période d'un relevé est une date de CALENDRIER, pas un instant vécu
 * quelque part : « juillet » désigne le même mois à Brest et à Tokyo. Elle doit
 * donc s'ancrer dans le fuseau où elle sera relue, et le serveur découpe les
 * périodes en UTC ({@code ObjectivePeriodSeries.split}, {@code atZone(UTC)}).
 *
 * <p>Minuit LOCAL faisait exactement ce que l'ancien commentaire disait vouloir
 * éviter : à l'est de Greenwich, `new Date('2026-07-01T00:00')` vaut
 * `2026-06-30T22:00Z` en heure d'été française. Le relevé du 1er juillet
 * tombait dans le seau de JUIN, et la revue d'objectifs affichait « la valeur
 * du mois d'avant » — le symptôme même que le raisonnement prêtait à l'autre
 * option.
 *
 * <p>Minuit UTC garde le jour saisi intact : la date n'y est plus déplacée par
 * aucun décalage.
 */
function minuitUtc(jour: string): Date {
  return new Date(jour + 'T00:00:00Z');
}

/** Le jour civil d'une date locale, au format que lit un champ `type="date"`. */
function jourCivil(d: Date): string {
  const mois = `${d.getMonth() + 1}`.padStart(2, '0');
  const jour = `${d.getDate()}`.padStart(2, '0');
  return `${d.getFullYear()}-${mois}-${jour}`;
}

/**
 * UNE PÉRIODE NE COMMENCE PAS DEMAIN.
 *
 * <p>Le champ acceptait n'importe quel jour à venir : on enregistrait un relevé
 * de janvier prochain, et il entrait dans les séries, les objectifs et les
 * cartes de contrôle comme une mesure prise — alors que rien n'avait été mesuré.
 * Une faute de frappe sur l'année suffisait (« 2027 » pour « 2026 »), et le
 * point faussait la tendance sans rien signaler.
 *
 * <p>Comparaison de chaînes : au format {@code AAAA-MM-JJ} l'ordre
 * lexicographique EST l'ordre chronologique, et aucun fuseau ne s'en mêle.
 */
function pasDansLAvenir(limite: string): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const valeur = (control.value ?? '') as string;
    return valeur && valeur > limite ? { future: true } : null;
  };
}

export interface KpisMeasurementDialogData {
  kpiId: string;
  defaultUnit?: string;
}

@Component({
  selector: 'qos-kpis-measurement-dialog',
  templateUrl: './kpis-measurement-dialog.component.html',
  styleUrls: ['./kpis-measurement-dialog.component.scss'],
  standalone: false
})
export class KpisMeasurementDialogComponent {

  submitting = false;

  readonly sources: MeasurementSource[] = ['MANUAL', 'COMPUTED', 'IMPORT', 'IOT_AGGREGATED'];

  /** Aujourd'hui : la borne haute du début de période, au champ comme au contrôle. */
  readonly aujourdhui = jourCivil(new Date());

  readonly form = this.fb.nonNullable.group({
    periodStart: ['', [Validators.required, pasDansLAvenir(this.aujourdhui)]],
    periodEnd:   ['', [Validators.required]],
    value:       [null as number | null, [Validators.required]],
    unit:        [this.data.defaultUnit ?? '', [Validators.maxLength(32)]],
    source:      ['MANUAL' as MeasurementSource],
    notes:       ['', [Validators.maxLength(1000)]]
  });

  constructor(
    private readonly fb: FormBuilder,
    private readonly svc: KpisService,
    private readonly auth: AuthService,
    private readonly snack: MatSnackBar,
    private readonly dialogRef: MatDialogRef<KpisMeasurementDialogComponent, MeasurementResponse>,
    @Inject(MAT_DIALOG_DATA) public readonly data: KpisMeasurementDialogData
  ) {}

  submit(): void {
    if (this.form.invalid || this.submitting) { this.form.markAllAsTouched(); return; }
    const v = this.form.getRawValue();
    if (v.value === null) {
      this.snack.open($localize`:@@kpis.measurement.value-required:Une valeur numérique est requise.`, $localize`:@@common.ok:OK`, { duration: 4000 });
      return;
    }
    // Le champ borne la saisie et le contrôle la refuse ; ici on refuse encore,
    // parce qu'un champ `type="date"` se contourne à la frappe sur certains
    // navigateurs, et qu'un relevé à venir n'a rien mesuré.
    if (v.periodStart > this.aujourdhui) {
      this.snack.open(
        $localize`:@@kpis.measurement.start-in-future:Le début de période ne peut pas être après aujourd'hui.`,
        $localize`:@@common.ok:OK`, { duration: 4000 });
      return;
    }
    // OWASP A03 — refuse swapped period bounds at the form layer
    if (minuitUtc(v.periodEnd) < minuitUtc(v.periodStart)) {
      this.snack.open($localize`:@@kpis.measurement.period-order:La fin de période doit être ≥ au début.`, $localize`:@@common.ok:OK`, { duration: 4000 });
      return;
    }
    this.submitting = true;
    this.svc.record(this.data.kpiId, {
      periodStart: minuitUtc(v.periodStart).toISOString(),
      periodEnd:   minuitUtc(v.periodEnd).toISOString(),
      value: v.value,
      unit:   v.unit?.trim() || undefined,
      source: v.source,
      recordedByUserId: this.auth.snapshot()?.userId,
      notes:  v.notes?.trim() || undefined
    })
      .pipe(finalize(() => (this.submitting = false)))
      .subscribe({
        next: m => { this.snack.open($localize`:@@kpis.measurement.saved:Mesure enregistrée.`, $localize`:@@common.ok:OK`, { duration: 2500 }); this.dialogRef.close(m); },
        error: err => {
          // eslint-disable-next-line no-console
          console.warn('[kpis-measurement] failed', err?.status, err?.error?.title);
          this.snack.open(safeErrorMessage(err, $localize`:@@kpis.dialog.save-error:Erreur lors de l'enregistrement.`), $localize`:@@common.ok:OK`, { duration: 4000 });
        }
      });
  }

  cancel(): void { this.dialogRef.close(); }
}
