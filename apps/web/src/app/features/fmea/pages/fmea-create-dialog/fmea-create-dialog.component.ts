import { Component, Inject, Optional } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { finalize } from 'rxjs/operators';

import { AuthService } from '../../../../core/auth/auth.service';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { FmeaService } from '../../fmea.service';
import { FmeaProjectResponse, FmeaType } from '../../fmea.types';

/**
 * Ce que l'appelant impose au dialogue, quand il ouvre depuis un contexte qui
 * ne laisse pas le choix.
 */
export interface FmeaCreateDialogData {
  /** Le produit auquel rattacher le projet, dès la création. */
  productId?: string;
  /**
   * Le type imposé.
   *
   * <p>Ouvert depuis l'onglet PFMEA d'un produit, le type EST connu : l'onglet
   * ne lit que les projets de processus. Laisser le choix permettrait de créer
   * un DFMEA depuis cet onglet, qui n'y apparaîtrait jamais — un brouillon
   * invisible, créé par un bouton qui a dit « oui ».
   */
  lockedType?: FmeaType;
}

@Component({
  selector: 'qos-fmea-create-dialog',
  templateUrl: './fmea-create-dialog.component.html',
  styleUrls: ['./fmea-create-dialog.component.scss'],
  standalone: false
})
export class FmeaCreateDialogComponent {

  submitting = false;

  readonly types: { value: FmeaType; label: string }[] = [
    { value: 'PROCESS_FMEA', label: $localize`:@@fmea.create.type-process:Processus (PFMEA)` },
    { value: 'DESIGN_FMEA',  label: $localize`:@@fmea.create.type-design:Conception (DFMEA)` },
    { value: 'SYSTEM_FMEA',  label: $localize`:@@fmea.type.system:Système` },
    { value: 'SERVICE_FMEA', label: $localize`:@@fmea.type.service:Service` },
    { value: 'BOW_TIE',      label: $localize`:@@fmea.create.type-bow-tie:Bow-tie (cyber/HSE)` }
  ];

  readonly form = this.fb.nonNullable.group({
    code: ['', [
      Validators.required, Validators.maxLength(120),
      Validators.pattern(/^[A-Za-z0-9][A-Za-z0-9._\-]{0,119}$/)
    ]],
    name: ['', [Validators.required, Validators.maxLength(250)]],
    scope: ['', [Validators.maxLength(1000)]],
    type: ['PROCESS_FMEA' as FmeaType, [Validators.required]],
    criticalRpnThreshold: [200, [Validators.required, Validators.min(1), Validators.max(1000)]]
  });

  constructor(
    private readonly fb: FormBuilder,
    private readonly svc: FmeaService,
    private readonly auth: AuthService,
    private readonly snack: MatSnackBar,
    private readonly dialogRef: MatDialogRef<FmeaCreateDialogComponent, FmeaProjectResponse>,
    @Optional() @Inject(MAT_DIALOG_DATA) readonly data?: FmeaCreateDialogData
  ) {
    // `@Optional()` : ce dialogue s'ouvre aussi SANS donnee, depuis la liste
    // FMEA, ou l'auteur choisit librement son type.
    if (data?.lockedType) {
      this.form.controls.type.setValue(data.lockedType);
    }
  }

  /** Le type est-il imposé par l'appelant ? Alors on ne le montre pas. */
  get typeImpose(): boolean {
    return !!this.data?.lockedType;
  }

  submit(): void {
    if (this.form.invalid || this.submitting) {
      this.form.markAllAsTouched();
      return;
    }
    const createdBy = this.auth.snapshot()?.userId;
    if (!createdBy) {
      this.snack.open($localize`:@@common.session-expired:Session expirée — veuillez vous reconnecter.`, $localize`:@@common.ok:OK`, { duration: 4000 });
      return;
    }
    this.submitting = true;
    const v = this.form.getRawValue();
    this.svc.create({
      code: v.code.trim(),
      name: v.name.trim(),
      scope: v.scope?.trim() || undefined,
      type: v.type,
      criticalRpnThreshold: v.criticalRpnThreshold,
      createdBy,
      // Rattache DES LA CREATION, en un seul appel.
      productId: this.data?.productId
    })
      .pipe(finalize(() => (this.submitting = false)))
      .subscribe({
        next: p => {
          this.snack.open($localize`:@@fmea.create.success:Projet FMEA créé.`, $localize`:@@common.ok:OK`, { duration: 2500 });
          this.dialogRef.close(p);
        },
        error: err => {
          // eslint-disable-next-line no-console
          console.warn('[fmea-create] failed', err?.status, err?.error?.title);
          this.snack.open(safeErrorMessage(err, $localize`:@@common.error-create:Erreur lors de la création.`), $localize`:@@common.ok:OK`, { duration: 4000 });
        }
      });
  }

  cancel(): void { this.dialogRef.close(); }
}
