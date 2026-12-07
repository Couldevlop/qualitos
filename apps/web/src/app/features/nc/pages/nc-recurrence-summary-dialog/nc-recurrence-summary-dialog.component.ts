import { Component, Inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { BehaviorSubject, Observable, catchError, finalize, of } from 'rxjs';

import { NcRecurrenceSummary } from '../../nc.types';
import { NcService } from '../../nc.service';

export interface NcRecurrenceSummaryDialogData {
  /** L'écart antérieur à relire. */
  ncId: string;
  /** Sa référence, affichée tout de suite : elle est déjà connue de l'appelant. */
  reference: string;
}

/**
 * Relire un écart antérieur SANS QUITTER la saisie en cours.
 *
 * <p>La question que se pose le déclarant est « est-ce le même problème ? », et
 * elle ne se tranche pas sur une référence et un titre : il faut la cause
 * racine qui avait été retenue, et ce qui avait été fait pour y répondre. Sans
 * cette fenêtre, il fallait ouvrir la fiche dans un autre onglet — donc perdre
 * la saisie en cours, ou renoncer à vérifier.
 *
 * <p>ELLE NE SE MODIFIE PAS, et c'est tout le propos : on ne vient pas corriger
 * l'écart de mars, on vient le lire. Elle se ferme d'un seul geste et rend la
 * main au formulaire, exactement là où il était.
 */
@Component({
  selector: 'qos-nc-recurrence-summary-dialog',
  templateUrl: './nc-recurrence-summary-dialog.component.html',
  styleUrls: ['./nc-recurrence-summary-dialog.component.scss'],
  standalone: false
})
export class NcRecurrenceSummaryDialogComponent {

  private readonly loadingSubject = new BehaviorSubject<boolean>(true);
  readonly loading$: Observable<boolean> = this.loadingSubject.asObservable();

  summary: NcRecurrenceSummary | null = null;
  failed = false;

  constructor(
    private readonly nc: NcService,
    private readonly dialogRef: MatDialogRef<NcRecurrenceSummaryDialogComponent>,
    @Inject(MAT_DIALOG_DATA) readonly data: NcRecurrenceSummaryDialogData
  ) {
    this.nc
      .ncRecurrenceSummary(data.ncId)
      .pipe(
        catchError(() => {
          // L'ECHEC SE DIT. Une fenetre vide laisserait croire que l'ecart n'a ni
          // cause racine ni action -- donc qu'il n'a jamais ete traite, ce qui
          // est precisement le contraire de ce qu'il faudrait conclure.
          this.failed = true;
          return of(null);
        }),
        finalize(() => this.loadingSubject.next(false))
      )
      .subscribe(summary => (this.summary = summary));
  }

  /** Le ☒ : on referme et on retrouve la saisie telle qu'on l'a laissée. */
  close(): void {
    this.dialogRef.close();
  }
}
