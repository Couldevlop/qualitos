import { Component, Inject, OnInit } from '@angular/core';
import { catalogCodes } from '../../../../core/catalogs/catalog-overrides';
import { FormBuilder, FormControl, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { BehaviorSubject } from 'rxjs';
import { debounceTime, distinctUntilChanged, finalize } from 'rxjs/operators';

import { safeErrorMessage } from '../../../../core/http/error-message';
import { DmaicService } from '../../dmaic.service';
import {
  POKAYOKE_MECHANISMS, POKAYOKE_TYPES, pokaYokeMechanismLabel, pokaYokeTypeLabel
} from '../../pokayoke.labels';
import {
  AssignmentResponse,
  DeviceSummary,
  PokaYokeMechanism,
  PokaYokeType
} from '../../dmaic.types';

/** Une page de la bibliothèque ; au-delà, la recherche serveur prend le relais. */
export const DEVICE_PAGE_SIZE = 100;
export const DEVICE_SEARCH_DEBOUNCE_MS = 250;

export interface DmaicPokaYokeDialogData {
  projectId: string;
}

@Component({
  selector: 'qos-dmaic-pokayoke-dialog',
  templateUrl: './dmaic-pokayoke-dialog.component.html',
  styleUrls: ['./dmaic-pokayoke-dialog.component.scss'],
  standalone: false
})
export class DmaicPokaYokeDialogComponent implements OnInit {

  submitting = false;
  loading = true;
  loadError: string | null = null;

  readonly types: readonly PokaYokeType[] = POKAYOKE_TYPES;
  /** Dans l'ordre du client (ADR 0111) ; les mots suivent par `pokaYokeMechanismLabel`. */
  readonly mechanisms = catalogCodes<PokaYokeMechanism>('pokayoke-mechanism', POKAYOKE_MECHANISMS);

  /** Des mots, jamais le code du serveur : un `PHYSICAL_SHAPE` n'apprend rien. */
  readonly typeLabel = pokaYokeTypeLabel;
  readonly mechanismLabel = pokaYokeMechanismLabel;

  readonly typeFilter      = new FormControl<PokaYokeType | ''>('');
  readonly mechanismFilter = new FormControl<PokaYokeMechanism | ''>('');
  /** Recherche serveur sur le code ou le nom : la liste ne montre qu'une page. */
  readonly searchFilter = new FormControl<string>('', { nonNullable: true });

  /** Dispositifs qui correspondent mais ne tiennent pas dans la page affichée. */
  hiddenCount = 0;

  devices$ = new BehaviorSubject<DeviceSummary[]>([]);

  readonly form = this.fb.nonNullable.group({
    deviceId: ['', [Validators.required]],
    note: ['']
  });

  constructor(
    private readonly fb: FormBuilder,
    private readonly svc: DmaicService,
    private readonly snack: MatSnackBar,
    private readonly dialogRef: MatDialogRef<DmaicPokaYokeDialogComponent, AssignmentResponse>,
    @Inject(MAT_DIALOG_DATA) public readonly data: DmaicPokaYokeDialogData
  ) {}

  ngOnInit(): void {
    this.refreshDevices();
    this.typeFilter.valueChanges.subscribe(() => this.refreshDevices());
    this.mechanismFilter.valueChanges.subscribe(() => this.refreshDevices());
    this.searchFilter.valueChanges
      .pipe(debounceTime(DEVICE_SEARCH_DEBOUNCE_MS), distinctUntilChanged())
      .subscribe(() => this.refreshDevices());
  }

  refreshDevices(): void {
    this.loading = true;
    this.svc.listDevices(0, DEVICE_PAGE_SIZE, this.typeFilter.value || undefined,
                         this.mechanismFilter.value || undefined, this.searchFilter.value.trim() || undefined)
      .pipe(finalize(() => (this.loading = false)))
      .subscribe({
        next: page => {
          this.devices$.next(page.content);
          this.hiddenCount = Math.max(0, page.totalElements - page.content.length);
          this.loadError = null;
        },
        error: err => {
          // eslint-disable-next-line no-console
          console.warn('[dmaic-pokayoke-dialog] catalog failed', err?.status, err?.error?.title);
          this.loadError = safeErrorMessage(err, $localize`:@@dmaic.pokayoke.catalog-unavailable:Catalogue Poka-Yoke indisponible.`);
        }
      });
  }

  submit(): void {
    if (this.form.invalid || this.submitting) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.submitting = true;
    this.svc.assignDevice(this.data.projectId, {
      deviceId: v.deviceId,
      note: v.note?.trim() || undefined
    })
      .pipe(finalize(() => (this.submitting = false)))
      .subscribe({
        next: a => {
          this.snack.open($localize`:@@dmaic.pokayoke.assigned:Poka-Yoke assigné.`, $localize`:@@common.ok:OK`, { duration: 2500 });
          this.dialogRef.close(a);
        },
        error: err => {
          // eslint-disable-next-line no-console
          console.warn('[dmaic-pokayoke] assign failed', err?.status, err?.error?.title);
          this.snack.open(safeErrorMessage(err, $localize`:@@dmaic.pokayoke.error-assign:Erreur lors de l'assignation.`), $localize`:@@common.ok:OK`, { duration: 4000 });
        }
      });
  }

  cancel(): void { this.dialogRef.close(); }
}
