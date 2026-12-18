import { Component, OnDestroy, OnInit } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { ActivatedRoute, Router } from '@angular/router';
import { BehaviorSubject, Observable, Subject, of } from 'rxjs';
import { catchError, map, startWith, switchMap, take, takeUntil } from 'rxjs/operators';

import { safeErrorMessage } from '../../../../core/http/error-message';
import { QOS_DIALOG_DEFAULTS } from '../../../../core/ui/dialog-defaults';
import { ProcedureWindowComponent, ProcedureWindowData } from '../../components/procedure-window/procedure-window.component';
import { statusLabel } from '../../procedure-document';
import { ProceduresIaService } from '../../procedures-ia.service';
import { ProcedureStatus, ProcedureSummary } from '../../procedures-ia.types';

export type HomeState =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'ready'; items: ProcedureSummary[] };

/**
 * Analyses IA › Nouveau processus : un bouton au milieu de la page ouvre la
 * fenêtre de génération. Sous lui, les procédures déjà commencées, pour
 * reprendre un brouillon enregistré.
 */
@Component({
  selector: 'qos-procedures-ia-home',
  templateUrl: './procedures-ia-home.component.html',
  styleUrls: ['./procedures-ia-home.component.scss'],
  standalone: false
})
export class ProceduresIaHomeComponent implements OnInit, OnDestroy {

  private readonly reload$ = new BehaviorSubject<void>(undefined);
  private readonly destroy$ = new Subject<void>();

  readonly state$: Observable<HomeState> = this.reload$.pipe(
    switchMap(() => this.svc.list().pipe(
      map((items): HomeState => ({ status: 'ready', items })),
      catchError(err => of<HomeState>({
        status: 'error',
        message: safeErrorMessage(err, $localize`:@@procia.home.load-failed:La liste des procédures n’a pas pu être chargée.`)
      })),
      startWith<HomeState>({ status: 'loading' })
    ))
  );

  constructor(
    private readonly svc: ProceduresIaService,
    private readonly dialog: MatDialog,
    private readonly route: ActivatedRoute,
    private readonly router: Router
  ) {}

  ngOnInit(): void {
    // Retour d'une réauthentification (second facteur) : on rouvre la
    // procédure où l'on signait, puis on efface le paramètre de l'adresse.
    this.route.queryParamMap.pipe(take(1), takeUntil(this.destroy$)).subscribe(params => {
      const id = params.get('open');
      if (id) {
        queueMicrotask(() => this.open(id));
        void this.router.navigate([], { relativeTo: this.route, queryParams: {}, replaceUrl: true });
      }
    });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  open(procedureId: string | null = null): void {
    const data: ProcedureWindowData = { procedureId };
    this.dialog.open(ProcedureWindowComponent, {
      ...QOS_DIALOG_DEFAULTS,
      panelClass: ['qos-dialog-panel', 'qos-procia-panel'],
      maxWidth: '96vw',
      ariaLabelledBy: 'procia-window-title',
      autoFocus: false,
      data
    }).afterClosed().pipe(takeUntil(this.destroy$)).subscribe(() => this.reload$.next());
  }

  statusText(status: ProcedureStatus): string {
    return statusLabel(status);
  }

  trackById(_: number, p: ProcedureSummary): string {
    return p.id;
  }
}
