import { Component, OnInit, ViewChild } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router } from '@angular/router';
import { BehaviorSubject, Observable, of } from 'rxjs';
import { catchError, finalize, shareReplay, switchMap, tap } from 'rxjs/operators';

import { deferredView } from '../../../../core/rx/deferred-view';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { ConfirmDialogComponent, ConfirmDialogData } from '../../../../shared/ui/confirm-dialog/confirm-dialog.component';
import { PdcaStepPanelComponent } from '../../components/pdca-step-panel/pdca-step-panel.component';
import { PdcaService } from '../../pdca.service';
import { PdcaCycleResponse, PdcaPhase, PdcaStatus, PdcaStepEvidence, PdcaStepResponse } from '../../pdca.types';
import { evidenceIcon, isStorageDisabled } from '../../step-evidence';
import { PdcaStepDialogComponent, PdcaStepDialogData } from '../pdca-step-dialog/pdca-step-dialog.component';

// OWASP A03 — defense-in-depth: the backend re-validates the UUID, but we
// also refuse malformed route params client-side to avoid any chance of
// open-redirect / path-traversal-style abuse if the value ever lands in
// URLs we construct from it later.
const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Une seule liste vide : le panneau ne se croit pas modifié à chaque passe. */
const NO_EVIDENCE: readonly PdcaStepEvidence[] = [];

@Component({
  selector: 'qos-pdca-detail',
  templateUrl: './pdca-detail.component.html',
  styleUrls: ['./pdca-detail.component.scss'],
  standalone: false
})
export class PdcaDetailComponent implements OnInit {

  // La preuve suit immédiatement l'échéance : « pour quand » puis « et voici
  // que c'est fait ». Les rejeter en fin de ligne aurait éloigné la pièce de la
  // date qu'elle justifie.
  readonly stepColumns = ['phase', 'title', 'status', 'dueDate', 'evidence', 'updatedAt'];

  cycle$!: Observable<PdcaCycleResponse | null>;
  private readonly loadingState$ = new BehaviorSubject<boolean>(false);
  readonly loading$ = deferredView(this.loadingState$);
  private readonly errorState$ = new BehaviorSubject<string | null>(null);
  readonly error$ = deferredView(this.errorState$);
  acting$ = new BehaviorSubject<boolean>(false);

  // --- preuves d'étape (§3.1, ADR 0061) ---------------------------------------
  // Une étape déclarée faite sans document ne prouve rien : elle affirme.

  /** Documents de chaque étape, indexés par identifiant d'étape (cinq au plus, ADR 0178). */
  readonly stepEvidences$ = new BehaviorSubject<Map<string, PdcaStepEvidence[]>>(new Map());

  /**
   * Vrai quand le stockage objet est coupé sur l'environnement : la fiche
   * l'annonce plutôt que d'offrir un bouton qui ne peut rien faire.
   */
  readonly evidenceStorageDisabled$ = new BehaviorSubject<boolean>(false);

  readonly evidenceIcon = evidenceIcon;

  /** L'étape dont le panneau est ouvert — une seule à la fois. */
  openStepId: string | null = null;

  @ViewChild(PdcaStepPanelComponent) private panel?: PdcaStepPanelComponent;

  private cycleId = '';
  private readonly reload$ = new BehaviorSubject<void>(undefined);

  constructor(
    private readonly route: ActivatedRoute,
    private readonly router: Router,
    private readonly pdca: PdcaService,
    private readonly dialog: MatDialog,
    private readonly snack: MatSnackBar
  ) {}

  ngOnInit(): void {
    const raw = this.route.snapshot.paramMap.get('id') ?? '';
    if (!UUID_RE.test(raw)) {
      this.snack.open($localize`:@@common.invalid-id:Identifiant invalide.`, $localize`:@@common.ok:OK`, { duration: 3000 });
      this.router.navigate(['/pdca']);
      return;
    }
    this.cycleId = raw;
    this.cycle$ = this.reload$.pipe(
      tap(() => { this.errorState$.next(null); this.loadingState$.next(true); }),
      switchMap(() => this.pdca.getCycle(this.cycleId).pipe(
        catchError(err => {
          // OWASP A09 — do not echo backend error.detail to the UI: it can
          // disclose stack traces, internal class names, or DB hints. Log
          // technical info to console for ops only.
          // eslint-disable-next-line no-console
          console.warn('[pdca-detail] getCycle failed', err?.status, err?.error?.title);
          this.errorState$.next(safeErrorMessage(err, $localize`:@@pdca.detail.not-found:Cycle introuvable.`));
          return of(null);
        }),
        finalize(() => this.loadingState$.next(false))
      )),
      shareReplay({ bufferSize: 1, refCount: true })
    );
    this.reload$.next();
    this.loadStepEvidences();
  }

  // --- preuves d'étape (§3.1, ADR 0061) ---------------------------------------

  /**
   * Chargement non bloquant : le tableau reste lisible même si le stockage est
   * coupé — la colonne « Preuve » affiche alors son état plutôt qu'une erreur en
   * travers de la fiche.
   */
  loadStepEvidences(): void {
    this.pdca.listStepEvidences(this.cycleId).subscribe({
      next: list => {
        const byStep = new Map<string, PdcaStepEvidence[]>();
        for (const e of list) {
          byStep.set(e.stepId, [...(byStep.get(e.stepId) ?? []), e]);
        }
        this.stepEvidences$.next(byStep);
        this.evidenceStorageDisabled$.next(false);
      },
      error: err => {
        // OWASP A09 — le détail technique va en console, jamais à l'écran.
        // eslint-disable-next-line no-console
        console.warn('[pdca-detail] listStepEvidences failed', err?.status, err?.error?.type);
        if (isStorageDisabled(err)) { this.evidenceStorageDisabled$.next(true); }
      }
    });
  }

  /** Documents d'une étape ; liste vide quand la ligne n'en porte pas encore. */
  stepEvidences(stepId: string): readonly PdcaStepEvidence[] {
    return this.stepEvidences$.value.get(stepId) ?? NO_EVIDENCE;
  }

  // --- panneau d'étape (ADR 0178) ----------------------------------------------

  openStep(cycle: PdcaCycleResponse): PdcaStepResponse | undefined {
    return cycle.steps.find(s => s.id === this.openStepId);
  }

  /** Ouvre l'étape, à la place de celle qui l'était ; un second geste la referme. */
  toggleStep(stepId: string): void {
    if (stepId === this.openStepId) {
      this.closeStep();
    } else {
      this.whenInputSafe(() => { this.openStepId = stepId; });
    }
  }

  /** Referme le panneau et rend le focus à la ligne d'où il s'était ouvert. */
  closeStep(): void {
    this.whenInputSafe(() => {
      const row = document.getElementById('pdca-step-' + this.openStepId);
      this.openStepId = null;
      row?.focus();
    });
  }

  onStepSaved(): void {
    this.reload$.next();
  }

  /** Une saisie non enregistrée ne se perd jamais sans qu'on l'ait accepté. */
  private whenInputSafe(proceed: () => void): void {
    if (!this.panel?.dirty) {
      proceed();
      return;
    }
    this.dialog.open(ConfirmDialogComponent, {
      data: <ConfirmDialogData>{
        title: $localize`:@@pdca.panel.leave-title:Abandonner la saisie en cours ?`,
        message: $localize`:@@pdca.panel.leave-message:Les modifications de cette étape ne sont pas enregistrées. Elles seront perdues.`,
        confirmLabel: $localize`:@@pdca.panel.leave-confirm:Abandonner la saisie`,
        cancelLabel: $localize`:@@pdca.panel.leave-cancel:Continuer la saisie`,
        destructive: true
      },
      autoFocus: false,
      restoreFocus: true,
      panelClass: 'qos-dialog-panel'
    }).afterClosed().subscribe(confirmed => {
      if (confirmed) { proceed(); }
    });
  }

  goBack(): void {
    this.whenInputSafe(() => this.router.navigate(['/pdca']));
  }

  openAddStep(currentPhase: PdcaStatus): void {
    const defaultPhase: PdcaPhase | undefined =
      currentPhase === 'PLAN' || currentPhase === 'DO'
        || currentPhase === 'CHECK' || currentPhase === 'ACT'
        ? currentPhase
        : undefined;
    const data: PdcaStepDialogData = { cycleId: this.cycleId, defaultPhase };
    this.dialog
      .open(PdcaStepDialogComponent, {
        data,
        autoFocus: 'first-tabbable',
        restoreFocus: true,
        panelClass: 'qos-dialog-panel'
      })
      .afterClosed()
      .subscribe(step => {
        if (step) {
          this.reload$.next();
        }
      });
  }

  advance(currentStatus: PdcaStatus): void {
    if (this.acting$.value) return;
    if (currentStatus === 'COMPLETED' || currentStatus === 'CANCELLED') return;
    // Quitter ACT clôt le cycle : la saisie en cours ne pourrait plus s'enregistrer.
    if (currentStatus === 'ACT') {
      this.whenInputSafe(() => this.advanceNow());
    } else {
      this.advanceNow();
    }
  }

  private advanceNow(): void {
    this.acting$.next(true);
    this.pdca
      .advanceCycle(this.cycleId)
      .pipe(finalize(() => this.acting$.next(false)))
      .subscribe({
        next: () => {
          this.snack.open($localize`:@@pdca.detail.advanced:Cycle avancé.`, $localize`:@@common.ok:OK`, { duration: 2500 });
          this.reload$.next();
        },
        error: err => {
          // eslint-disable-next-line no-console
          console.warn('[pdca-detail] advance failed', err?.status, err?.error?.title);
          this.snack.open(safeErrorMessage(err, $localize`:@@pdca.detail.advance-error:Erreur lors de l'avancement.`),
            $localize`:@@common.ok:OK`, { duration: 4000 });
        }
      });
  }

  cancel(): void {
    if (this.acting$.value) return;
    this.whenInputSafe(() => this.cancelNow());
  }

  private cancelNow(): void {
    this.acting$.next(true);
    this.pdca
      .cancelCycle(this.cycleId)
      .pipe(finalize(() => this.acting$.next(false)))
      .subscribe({
        next: () => {
          this.snack.open($localize`:@@pdca.detail.cancelled:Cycle annulé.`, $localize`:@@common.ok:OK`, { duration: 2500 });
          this.reload$.next();
        },
        error: err => {
          // eslint-disable-next-line no-console
          console.warn('[pdca-detail] cancel failed', err?.status, err?.error?.title);
          this.snack.open(safeErrorMessage(err, $localize`:@@pdca.detail.cancel-error:Erreur lors de l'annulation.`),
            $localize`:@@common.ok:OK`, { duration: 4000 });
        }
      });
  }

  isTerminal(status: PdcaStatus): boolean {
    return status === 'COMPLETED' || status === 'CANCELLED';
  }

  statusBadge(status: PdcaStatus): string {
    return 'badge badge-' + status.toLowerCase();
  }

  stepStatusBadge(status: PdcaStepResponse['status']): string {
    return 'badge badge-' + status.toLowerCase();
  }

  phaseColor(phase: PdcaPhase): string {
    return 'phase phase-' + phase.toLowerCase();
  }
}
