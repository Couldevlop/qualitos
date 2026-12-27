import {
  Component, ElementRef, EventEmitter, Inject, Input, LOCALE_ID, OnChanges, Output, SimpleChanges, ViewChild
} from '@angular/core';
import { AbstractControl, FormBuilder, ValidationErrors, Validators } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { MAT_FORM_FIELD_DEFAULT_OPTIONS } from '@angular/material/form-field';
import { MatSnackBar } from '@angular/material/snack-bar';
import { EMPTY, from } from 'rxjs';
import { catchError, concatMap, finalize } from 'rxjs/operators';

import { safeErrorMessage } from '../../../../core/http/error-message';
import { ConfirmDialogComponent, ConfirmDialogData } from '../../../../shared/ui/confirm-dialog/confirm-dialog.component';
import { formatMeasure, measureResult, parseMeasure } from '../../measure';
import { PdcaService } from '../../pdca.service';
import {
  ActDecision, MeasureResult, PdcaStepContent, PdcaStepEvidence, PdcaStepResponse, StepStatus, UpdatePdcaStepRequest
} from '../../pdca.types';
import {
  evidenceIcon, evidenceLimitMessage, evidenceRefusal, isStorageDisabled, MAX_STEP_EVIDENCES
} from '../../step-evidence';

export const MAX_TEXT = 4000;
export const MAX_UNIT = 20;

function measureValidator(control: AbstractControl<string>): ValidationErrors | null {
  return parseMeasure(control.value) === undefined ? { measure: true } : null;
}

/**
 * Le panneau d'une étape PDCA (ADR 0178) : les champs communs, ceux de sa phase,
 * ses documents, un seul bouton d'enregistrement.
 *
 * <p>Il ne ferme rien lui-même : il demande à l'être (`closed`), et la fiche
 * vérifie d'abord `dirty` pour ne pas perdre une saisie en silence.
 */
@Component({
  selector: 'qos-pdca-step-panel',
  templateUrl: './pdca-step-panel.component.html',
  styleUrls: ['./pdca-step-panel.component.scss'],
  // « À choisir » doit se lire sans avoir à entrer dans le champ Responsable.
  providers: [{
    provide: MAT_FORM_FIELD_DEFAULT_OPTIONS,
    useValue: { appearance: 'outline', floatLabel: 'always' }
  }],
  standalone: false
})
export class PdcaStepPanelComponent implements OnChanges {

  @Input({ required: true }) step!: PdcaStepResponse;
  @Input({ required: true }) cycleId!: string;
  @Input() evidences: readonly PdcaStepEvidence[] = [];
  @Input() readOnly = false;
  @Input() storageDisabled = false;

  @Output() readonly saved = new EventEmitter<PdcaStepResponse>();
  @Output() readonly closed = new EventEmitter<void>();
  @Output() readonly evidencesChanged = new EventEmitter<void>();

  @ViewChild('heading', { static: true }) private heading!: ElementRef<HTMLElement>;

  readonly statuses: StepStatus[] = ['PENDING', 'IN_PROGRESS', 'DONE'];
  readonly maxText = MAX_TEXT;
  readonly maxUnit = MAX_UNIT;
  readonly icon = evidenceIcon;

  readonly form = this.fb.nonNullable.group({
    status: 'PENDING' as StepStatus,
    assigneeId: this.fb.control<string | null>(null),
    dueDate: '',
    mainCause: ['', Validators.maxLength(MAX_TEXT)],
    comments: ['', Validators.maxLength(MAX_TEXT)],
    actionTaken: ['', Validators.maxLength(MAX_TEXT)],
    implementedOn: '',
    baseline: ['', measureValidator],
    target: ['', measureValidator],
    measured: ['', measureValidator],
    unit: ['', Validators.maxLength(MAX_UNIT)],
    actDecision: '' as ActDecision | '',
    followUp: ['', Validators.maxLength(MAX_TEXT)]
  });

  saving = false;
  attaching = false;
  error: string | null = null;

  /** L'étape telle que le moteur l'a rendue en dernier. */
  private current!: PdcaStepResponse;

  constructor(
    private readonly fb: FormBuilder,
    private readonly pdca: PdcaService,
    private readonly dialog: MatDialog,
    private readonly snack: MatSnackBar,
    @Inject(LOCALE_ID) private readonly locale: string
  ) {}

  ngOnChanges(changes: SimpleChanges): void {
    const other = !!changes['step'] && this.step.id !== this.current?.id;
    // Un rechargement de la fiche ne doit pas écraser une saisie en cours. Un
    // cycle devenu clos, lui, se relit tel qu'il a été enregistré.
    if (other || this.readOnly || !this.form.dirty) {
      this.reset(this.step);
    }
    if (other) {
      this.heading.nativeElement.focus();
    }
  }

  /** Une saisie n'a pas encore été enregistrée. */
  get dirty(): boolean { return this.form.dirty; }

  /** Pendant la saisie, le calcul local ; une fois enregistré, le verdict du moteur. */
  get result(): MeasureResult {
    if (!this.form.dirty && this.current.result) { return this.current.result; }
    const v = this.form.getRawValue();
    return measureResult(parseMeasure(v.baseline), parseMeasure(v.target), parseMeasure(v.measured));
  }

  get measuredPlaceholder(): string {
    const unit = this.form.controls.unit.value.trim();
    return unit
      ? $localize`:@@pdca.panel.measured-placeholder-unit:À saisir (${unit}:unit:)`
      : $localize`:@@pdca.panel.measured-placeholder:À saisir`;
  }

  get storageOff(): boolean { return this.storageDisabled || this.storageRefused; }
  private storageRefused = false;

  save(): void {
    if (this.saving || this.readOnly) { return; }
    this.error = null;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.error = $localize`:@@pdca.panel.invalid:Une valeur saisie n'est pas valide : corrigez-la avant d'enregistrer.`;
      return;
    }
    const stepId = this.step.id;
    this.saving = true;
    this.pdca.updateStep(this.cycleId, stepId, this.request())
      .pipe(finalize(() => (this.saving = false)))
      .subscribe({
        next: step => {
          if (this.step.id === stepId) { this.reset(step); }
          this.snack.open($localize`:@@pdca.panel.saved:Étape enregistrée.`,
            $localize`:@@common.ok:OK`, { duration: 2500 });
          this.saved.emit(step);
        },
        error: err => {
          // eslint-disable-next-line no-console
          console.warn('[pdca-step-panel] updateStep failed', err?.status, err?.error?.title);
          if (this.step.id !== stepId) { return; }
          const reason = safeErrorMessage(err, $localize`:@@pdca.panel.save-error:Échec de l'enregistrement.`);
          this.error = $localize`:@@pdca.panel.save-kept:${reason}:reason: Votre saisie est conservée.`;
        }
      });
  }

  // --- documents ---------------------------------------------------------------

  pickFiles(input: HTMLInputElement): void {
    if (this.attaching) { return; }
    if (this.evidences.length >= MAX_STEP_EVIDENCES) {
      this.tell(evidenceLimitMessage());
      return;
    }
    // Sans cette remise à zéro, rechoisir le même fichier après un échec ne
    // déclencherait aucun événement.
    input.value = '';
    input.click();
  }

  onFilesSelected(input: HTMLInputElement): void {
    const files = Array.from(input.files ?? []);
    if (!files.length) { return; }
    if (this.evidences.length + files.length > MAX_STEP_EVIDENCES) {
      this.tell(evidenceLimitMessage());
      return;
    }
    const stepId = this.step.id;
    this.attaching = true;
    from(files).pipe(
      concatMap(file => this.pdca.uploadStepEvidence(this.cycleId, stepId, file).pipe(
        catchError(err => {
          // eslint-disable-next-line no-console
          console.warn('[pdca-step-panel] uploadStepEvidence failed', err?.status, err?.error?.type);
          if (isStorageDisabled(err)) {
            this.storageRefused = true;
          } else {
            this.tell(evidenceRefusal(err));
          }
          return EMPTY;
        })
      )),
      finalize(() => {
        this.attaching = false;
        this.evidencesChanged.emit();
      })
    ).subscribe(() => this.snack.open($localize`:@@pdca.evidence.added:Preuve jointe à l'étape.`,
      $localize`:@@common.ok:OK`, { duration: 2500 }));
  }

  /** Le retrait se confirme : c'est le seul geste qui fait disparaître une preuve d'un dossier d'audit. */
  removeEvidence(evidence: PdcaStepEvidence): void {
    if (this.attaching) { return; }
    this.dialog.open(ConfirmDialogComponent, {
      data: <ConfirmDialogData>{
        title: $localize`:@@pdca.evidence.remove-title:Retirer la preuve de cette étape ?`,
        message: $localize`:@@pdca.evidence.remove-message:La pièce sera définitivement retirée. Une étape déclarée faite sans preuve s'affirme faite sans le démontrer : ce retrait est traçable.`,
        confirmLabel: $localize`:@@common.delete:Supprimer`,
        destructive: true
      },
      autoFocus: false,
      restoreFocus: true,
      panelClass: 'qos-dialog-panel'
    }).afterClosed().subscribe(confirmed => {
      if (!confirmed) { return; }
      this.attaching = true;
      this.pdca.deleteStepEvidence(this.cycleId, evidence.stepId, evidence.id)
        .pipe(finalize(() => (this.attaching = false)))
        .subscribe({
          next: () => this.evidencesChanged.emit(),
          error: err => {
            // eslint-disable-next-line no-console
            console.warn('[pdca-step-panel] deleteStepEvidence failed', err?.status, err?.error?.type);
            this.tell(safeErrorMessage(err, $localize`:@@pdca.evidence.remove-error:Échec du retrait de la preuve.`));
          }
        });
    });
  }

  removeAria(evidence: PdcaStepEvidence): string {
    const name = evidence.originalFilename || evidence.id;
    return $localize`:@@pdca.evidence.remove-aria:Retirer le document : ${name}:name:`;
  }

  // --- interne -------------------------------------------------------------------

  private tell(message: string): void {
    this.snack.open(message, $localize`:@@common.ok:OK`, { duration: 5000 });
  }

  /** Repose le formulaire sur l'état enregistré : plus rien n'est en attente. */
  private reset(step: PdcaStepResponse): void {
    this.current = step;
    this.error = null;
    this.form.reset({
      status: step.status,
      assigneeId: step.assigneeId ?? null,
      dueDate: step.dueDate ?? '',
      mainCause: step.mainCause ?? '',
      comments: step.comments ?? '',
      actionTaken: step.actionTaken ?? '',
      implementedOn: step.implementedOn ?? '',
      baseline: formatMeasure(step.baselineValue, this.locale),
      target: formatMeasure(step.targetValue, this.locale),
      measured: formatMeasure(step.measuredValue, this.locale),
      unit: step.measureUnit ?? '',
      actDecision: step.actDecision ?? '',
      followUp: step.followUp ?? ''
    });
    if (this.readOnly) { this.form.disable(); } else { this.form.enable(); }
  }

  /** L'état complet du panneau : ce qui est vide part à `null`, donc s'efface. */
  private request(): UpdatePdcaStepRequest {
    const v = this.form.getRawValue();
    return {
      status: v.status,
      assigneeId: v.assigneeId || null,
      dueDate: v.dueDate || null,
      ...this.phaseContent()
    };
  }

  private phaseContent(): PdcaStepContent {
    const v = this.form.getRawValue();
    const text = (value: string): string | null => value.trim() || null;
    switch (this.step.phase) {
      case 'PLAN':
        return { mainCause: text(v.mainCause), comments: text(v.comments) };
      case 'DO':
        return { actionTaken: text(v.actionTaken), implementedOn: v.implementedOn || null };
      case 'CHECK':
        return {
          baselineValue: parseMeasure(v.baseline), targetValue: parseMeasure(v.target),
          measuredValue: parseMeasure(v.measured), measureUnit: text(v.unit), comments: text(v.comments)
        };
      case 'ACT':
        return { actDecision: v.actDecision || null, followUp: text(v.followUp) };
    }
  }
}
