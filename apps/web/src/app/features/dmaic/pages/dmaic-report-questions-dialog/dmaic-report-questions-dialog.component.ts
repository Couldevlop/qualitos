import { Component, Inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

/** Une question proposée au rapport : son code, envoyé au serveur, et son libellé. */
export interface ReportQuestion {
  code: string;
  label: string;
}

/** Une phase du rapport et ses questions, dans l'ordre où le rapport les imprime. */
export interface ReportPhase {
  /** Identifiant stable de la phase, pour les repères de test. */
  key: string;
  letter: string;
  title: string;
  questions: ReportQuestion[];
}

export interface ReportQuestionsDialogData {
  phases: ReportPhase[];
}

/** L'état d'une phase dans la fenêtre : tout extraire, ou les questions gardées. */
interface PhaseChoice {
  phase: ReportPhase;
  all: boolean;
  kept: Set<string>;
}

/**
 * CHOISIR LES QUESTIONS DU RAPPORT CLIENT, PHASE PAR PHASE.
 *
 * <p>Chaque phase pose d'abord « Voulez-vous tout extraire ? ». « Oui » garde
 * la phase entière, comme avant. « Non » déplie ses questions, TOUTES
 * cochées : on décoche celles à laisser hors du rapport.
 *
 * <p>La fenêtre rend les codes des questions ÉCARTÉES — une liste vide quand
 * rien ne l'est —, ou `undefined` quand on renonce. Seules les questions se
 * choisissent : le reste du rapport ne change pas.
 */
@Component({
  selector: 'qos-dmaic-report-questions-dialog',
  templateUrl: './dmaic-report-questions-dialog.component.html',
  styleUrls: ['./dmaic-report-questions-dialog.component.scss'],
  standalone: false
})
export class DmaicReportQuestionsDialogComponent {

  readonly choices: PhaseChoice[];

  constructor(
    private readonly ref: MatDialogRef<DmaicReportQuestionsDialogComponent, string[]>,
    @Inject(MAT_DIALOG_DATA) readonly data: ReportQuestionsDialogData
  ) {
    this.choices = data.phases
      .filter(p => p.questions.length)
      .map(phase => ({ phase, all: true, kept: new Set(phase.questions.map(q => q.code)) }));
  }

  setAll(choice: PhaseChoice, all: boolean): void {
    choice.all = all;
  }

  toggle(choice: PhaseChoice, code: string): void {
    if (choice.kept.has(code)) {
      choice.kept.delete(code);
    } else {
      choice.kept.add(code);
    }
  }

  /** Les codes écartés : seulement ceux des phases où l'on a répondu « Non ». */
  get excluded(): string[] {
    return this.choices
      .filter(c => !c.all)
      .flatMap(c => c.phase.questions.filter(q => !c.kept.has(q.code)).map(q => q.code));
  }

  extract(): void {
    this.ref.close(this.excluded);
  }

  cancel(): void {
    this.ref.close(undefined);
  }
}
