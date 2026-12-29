import { Component } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { concatMap, EMPTY, from, Observable, of } from 'rxjs';
import { catchError, finalize, tap } from 'rxjs/operators';

import { saveBlobAs } from '../../../../core/http/file-download';
import { StandardsService } from '../../standards.service';
import { NormImportIssue, NormImportPreview } from '../../standards.types';

/** Un classeur choisi, une norme : son aperçu, puis son sort. */
export interface NormFile {
  file: File;
  state: 'READING' | 'READY' | 'INVALID' | 'FAILED' | 'IMPORTING' | 'IMPORTED';
  preview?: NormImportPreview;
  issues: NormImportIssue[];
  issueCount: number;
  /** Pourquoi le classeur n'a pas pu être lu ou importé, quand ce n'est pas un défaut de son contenu. */
  failure?: string;
}

/**
 * Importer la ou les normes d'un client depuis le modèle Excel (ADR 0182).
 *
 * Rien n'est enregistré avant la validation : chaque classeur est d'abord lu et montré, avec
 * ses défauts ligne par ligne. Un classeur en erreur n'empêche pas d'importer les autres.
 */
@Component({
  selector: 'qos-norm-import-dialog',
  templateUrl: './norm-import-dialog.component.html',
  styleUrls: ['./norm-import-dialog.component.scss'],
  standalone: false
})
export class NormImportDialogComponent {

  submitting = false;
  files: NormFile[] = [];
  /** Le classeur dont le contenu est déplié : un seul, car une norme peut compter deux mille lignes. */
  shown?: NormFile;
  /** Au moins une norme est entrée au catalogue : la liste doit se relire, même après un échec partiel. */
  private imported = false;

  readonly form = this.fb.nonNullable.group({
    rightsConfirmed: [false, [Validators.requiredTrue]],
    aiTextAllowed: [false]
  });

  constructor(
    private readonly fb: FormBuilder,
    private readonly standards: StandardsService,
    private readonly snack: MatSnackBar,
    private readonly dialogRef: MatDialogRef<NormImportDialogComponent, boolean>
  ) {}

  get ready(): NormFile[] {
    return this.files.filter(f => f.state === 'READY');
  }

  get reading(): boolean {
    return this.files.some(f => f.state === 'READING');
  }

  get blockedReason(): string {
    if (this.reading) {
      return $localize`:@@standards.import.blocked-reading:Lecture des classeurs en cours…`;
    }
    return this.ready.length
      ? $localize`:@@standards.import.blocked-rights:Confirmez le droit d'utiliser ces textes.`
      : $localize`:@@standards.import.blocked-file:Choisissez un classeur sans erreur.`;
  }

  downloadTemplate(): void {
    this.standards.downloadImportTemplate().subscribe({
      next: blob => saveBlobAs(blob, 'modele-import-norme.xlsx'),
      error: () => this.snack.open(
        $localize`:@@standards.import.template-failed:Le modèle n'a pas pu être téléchargé.`,
        $localize`:@@common.close:Fermer`, { duration: 4000 })
    });
  }

  choose(event: Event): void {
    const input = event.target as HTMLInputElement;
    const chosen = Array.from(input.files ?? []).map<NormFile>(file => (
      { file, state: 'READING', issues: [], issueCount: 0 }));
    // Vidé, pour qu'un classeur corrigé sous le même nom puisse être choisi de nouveau.
    input.value = '';
    this.files = [...this.files, ...chosen];
    from(chosen).pipe(concatMap(f => this.read(f))).subscribe();
  }

  remove(entry: NormFile): void {
    this.files = this.files.filter(f => f !== entry);
  }

  submit(): void {
    if (this.form.invalid || this.submitting || this.reading || !this.ready.length) {
      this.form.markAllAsTouched();
      return;
    }
    this.submitting = true;
    const { rightsConfirmed, aiTextAllowed } = this.form.getRawValue();
    from(this.ready).pipe(
      concatMap(f => this.importOne(f, rightsConfirmed, aiTextAllowed)),
      finalize(() => (this.submitting = false))
    ).subscribe({ complete: () => this.conclude() });
  }

  cancel(): void {
    this.dialogRef.close(this.imported);
  }

  describe(issue: NormImportIssue): string {
    const { column, sheet, value } = issue;
    switch (issue.code) {
      case 'SHEET_MISSING':
        return $localize`:@@standards.import.issue.sheet-missing:la feuille « ${sheet}:sheet: » est absente ou vide.`;
      case 'COLUMN_MISSING':
        return $localize`:@@standards.import.issue.column-missing:la colonne « ${column}:column: » est absente.`;
      case 'VALUE_REQUIRED':
        return $localize`:@@standards.import.issue.value-required:« ${column}:column: » est à renseigner.`;
      case 'VALUE_TOO_LONG':
        return $localize`:@@standards.import.issue.value-too-long:« ${column}:column: » est trop long.`;
      case 'VALUE_UNKNOWN':
        return $localize`:@@standards.import.issue.value-unknown:« ${value}:value: » n'est pas une valeur admise pour « ${column}:column: ».`;
      case 'CELL_IN_ERROR':
        return $localize`:@@standards.import.issue.cell-in-error:« ${column}:column: » contient une erreur Excel (${value}:value:).`;
      case 'DUPLICATE_REQUIREMENT':
        return $localize`:@@standards.import.issue.duplicate:l'exigence « ${value}:value: » figure déjà dans cette clause.`;
      case 'TITLE_MISMATCH':
        return $localize`:@@standards.import.issue.title-mismatch:« ${column}:column: » diffère de celui déjà donné pour le même code.`;
      case 'NO_REQUIREMENT':
        return $localize`:@@standards.import.issue.no-requirement:aucune exigence n'est saisie.`;
      case 'TOO_MANY_REQUIREMENTS':
        return $localize`:@@standards.import.issue.too-many:le classeur compte trop d'exigences (2 000 au plus).`;
      case 'TEXT_TOO_LARGE':
        return $localize`:@@standards.import.issue.text-too-large:le texte du classeur est trop volumineux.`;
      case 'CODE_ALREADY_USED':
        return $localize`:@@standards.import.issue.code-used:le code « ${value}:value: » existe déjà dans votre catalogue.`;
      case 'NUMERIC_CODE':
        return $localize`:@@standards.import.issue.numeric-code:le code « ${value}:value: » est saisi en nombre : vérifiez qu'Excel ne l'a pas changé (8.10 devient 8.1).`;
    }
  }

  private read(entry: NormFile): Observable<unknown> {
    // Retiré pendant l'attente : inutile de l'envoyer.
    if (!this.files.includes(entry)) return EMPTY;
    return this.standards.previewImport(entry.file).pipe(
      tap(preview => {
        entry.preview = preview;
        entry.issues = preview.issues;
        entry.issueCount = preview.issueCount;
        entry.state = preview.importable ? 'READY' : 'INVALID';
      }),
      catchError(err => this.fail(entry, err))
    );
  }

  private importOne(entry: NormFile, rights: boolean, ai: boolean): Observable<unknown> {
    entry.state = 'IMPORTING';
    return this.standards.importNorm(entry.file, rights, ai).pipe(
      tap(() => {
        entry.state = 'IMPORTED';
        this.imported = true;
      }),
      catchError(err => this.fail(entry, err))
    );
  }

  /** L'échec d'un classeur s'écrit sur sa ligne : les suivants continuent. */
  private fail(entry: NormFile, err: { status?: number; error?: { issues?: NormImportIssue[] } }): Observable<never[]> {
    const issues = err?.error?.issues;
    if (issues?.length) {
      entry.state = 'INVALID';
      entry.issues = issues;
      entry.issueCount = issues.length;
      return of([]);
    }
    entry.state = 'FAILED';
    entry.failure = this.failureFor(err?.status);
    return of([]);
  }

  private failureFor(status: number | undefined): string {
    if (status === 422) {
      return $localize`:@@standards.import.unreadable:Ce fichier n'a pas pu être lu. Partez du modèle Excel (.xlsx, 5 Mo au plus).`;
    }
    if (status === 403) {
      return $localize`:@@standards.import.forbidden:Seul l'administrateur de votre organisation peut importer une norme.`;
    }
    return $localize`:@@standards.import.failed:L'opération n'a pas abouti. Réessayez dans un instant.`;
  }

  private conclude(): void {
    const done = this.files.filter(f => f.state === 'IMPORTED').length;
    if (done === this.files.length) {
      this.snack.open($localize`:@@standards.import.done:Import terminé : ${done}:count: norme(s) ajoutée(s) à vos adoptions.`,
        $localize`:@@common.ok:OK`, { duration: 4000 });
      this.dialogRef.close(true);
    }
  }
}
