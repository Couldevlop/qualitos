import { Component, Inject } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { finalize } from 'rxjs/operators';

import { AuthService } from '../../../../core/auth/auth.service';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { KpisService } from '../../kpis.service';
import { MeasurementResponse, MeasurementSource } from '../../kpis.types';

/**
 * Le jour saisi, à minuit, dans le fuseau de celui qui saisit.
 *
 * <p>`new Date('2026-07-01')` est minuit UTC, `new Date('2026-07-01T00:00')`
 * minuit local : la différence est d'une à deux heures, et elle suffit à faire
 * basculer un relevé dans le mois précédent pour qui travaille à l'est de
 * Greenwich. Le champ portait l'heure, la convention était donc locale ; elle
 * le reste maintenant qu'il ne porte plus que le jour.
 */
function minuitLocal(jour: string): Date {
  return new Date(jour + 'T00:00');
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

  readonly form = this.fb.nonNullable.group({
    periodStart: ['', [Validators.required]],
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
    // OWASP A03 — refuse swapped period bounds at the form layer
    if (minuitLocal(v.periodEnd) < minuitLocal(v.periodStart)) {
      this.snack.open($localize`:@@kpis.measurement.period-order:La fin de période doit être ≥ au début.`, $localize`:@@common.ok:OK`, { duration: 4000 });
      return;
    }
    this.submitting = true;
    this.svc.record(this.data.kpiId, {
      periodStart: minuitLocal(v.periodStart).toISOString(),
      periodEnd:   minuitLocal(v.periodEnd).toISOString(),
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
