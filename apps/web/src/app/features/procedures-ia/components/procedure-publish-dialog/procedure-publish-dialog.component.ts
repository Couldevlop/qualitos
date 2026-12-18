import { Component, Inject, OnDestroy, OnInit } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';

import { safeErrorMessage } from '../../../../core/http/error-message';
import { ProceduresIaService } from '../../procedures-ia.service';
import { DocumentProcess, ProcedureView } from '../../procedures-ia.types';

export interface ProcedurePublishDialogData {
  procedureId: string;
}

/**
 * « Valider et créer le processus » : la procédure approuvée devient un document
 * de la GED, classé sous le processus documentaire choisi. Le dialogue se ferme
 * sur la procédure rendue par le serveur (qui porte alors son document GED), ou
 * sans valeur si l'on renonce.
 */
@Component({
  selector: 'qos-procedure-publish-dialog',
  templateUrl: './procedure-publish-dialog.component.html',
  styleUrls: ['./procedure-publish-dialog.component.scss'],
  standalone: false
})
export class ProcedurePublishDialogComponent implements OnInit, OnDestroy {

  processes: DocumentProcess[] | null = null;
  processId = '';
  loadError = '';
  error = '';
  busy = false;

  private readonly destroy$ = new Subject<void>();

  constructor(
    private readonly svc: ProceduresIaService,
    private readonly ref: MatDialogRef<ProcedurePublishDialogComponent, ProcedureView>,
    @Inject(MAT_DIALOG_DATA) private readonly data: ProcedurePublishDialogData
  ) {}

  ngOnInit(): void {
    this.svc.documentProcesses().pipe(takeUntil(this.destroy$)).subscribe({
      next: list => {
        this.processes = [...list].sort((a, b) => a.position - b.position || a.name.localeCompare(b.name));
        this.processId = this.processes[0]?.id ?? '';
      },
      error: err => {
        this.processes = [];
        this.loadError = safeErrorMessage(err,
          $localize`:@@procia.publish.load-failed:Les processus documentaires n’ont pas pu être chargés.`);
      }
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  get canSubmit(): boolean {
    return !this.busy && !!this.processId;
  }

  submit(): void {
    if (!this.canSubmit) { return; }
    this.busy = true;
    this.error = '';
    this.svc.publish(this.data.procedureId, this.processId).pipe(takeUntil(this.destroy$)).subscribe({
      next: v => this.ref.close(v),
      error: err => {
        this.busy = false;
        this.error = safeErrorMessage(err, $localize`:@@procia.error.unknown:Erreur inconnue.`);
      }
    });
  }

  cancel(): void {
    this.ref.close();
  }
}
