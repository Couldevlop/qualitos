import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, Subject, throwError } from 'rxjs';

import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { StandardsService } from '../../standards.service';
import { NormImportIssue, NormImportIssueCode, NormImportPreview } from '../../standards.types';
import { NormImportDialogComponent } from './norm-import-dialog.component';

/** Import d'une norme (ADR 0182) : voir avant d'enregistrer, et ne rien taire de ce qui bloque. */
describe('NormImportDialogComponent', () => {
  let fixture: ComponentFixture<NormImportDialogComponent>;
  let component: NormImportDialogComponent;
  let standards: jasmine.SpyObj<StandardsService>;
  let dialogRef: jasmine.SpyObj<MatDialogRef<NormImportDialogComponent>>;
  let snack: jasmine.SpyObj<MatSnackBar>;
  let el: HTMLElement;

  const issue = (code: NormImportIssueCode, over: Partial<NormImportIssue> = {}): NormImportIssue =>
    ({ severity: 'ERROR', code, sheet: 'Exigences', line: 4, column: 'Obligation', value: 'Bof', ...over });

  const preview = (over: Partial<NormImportPreview> = {}): NormImportPreview => ({
    norm: {
      code: 'ATELIER-1', name: "Règles d'atelier", version: '2026', publisher: '',
      sections: [{ code: '4', title: 'Atelier', clauses: [{ code: '4.1', title: 'Accueil',
        requirements: [{ code: '4.1.1', text: 'Présenter les consignes', obligation: 'MUST' }] }] }]
    },
    clauses: 1, requirements: 1, mandatory: 1, issues: [], issueCount: 0, importable: true, ...over
  });

  const file = (name = 'a.xlsx'): File => new File(['x'], name);
  const choose = (...files: File[]): void => {
    component.choose({ target: { files, value: 'x' } } as unknown as Event);
    fixture.detectChanges();
  };
  const all = (name: string): HTMLElement[] => Array.from(el.querySelectorAll(`[data-test="${name}"]`));
  const submitButton = (): HTMLButtonElement => el.querySelector('button[type="submit"]') as HTMLButtonElement;

  beforeEach(async () => {
    standards = jasmine.createSpyObj<StandardsService>('StandardsService',
      ['downloadImportTemplate', 'previewImport', 'importNorm']);
    standards.previewImport.and.returnValue(of(preview()));
    standards.importNorm.and.returnValue(of({ standardId: 's', adoptionId: 'a', code: 'ATELIER-1' }));
    dialogRef = jasmine.createSpyObj<MatDialogRef<NormImportDialogComponent>>('MatDialogRef', ['close']);
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);
    await TestBed.configureTestingModule({
      declarations: [NormImportDialogComponent],
      imports: [SharedModule, UiModule, NoopAnimationsModule],
      providers: [
        { provide: StandardsService, useValue: standards },
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MatSnackBar, useValue: snack }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(NormImportDialogComponent);
    component = fixture.componentInstance;
    el = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
  });

  it('montre ce qui serait importé, sans rien enregistrer', () => {
    choose(file());

    expect(el.textContent).toContain('ATELIER-1');
    expect(all('compte')[0].textContent).toContain('1 exigence(s) dont 1 obligatoire(s)');
    expect(all('contenu').length).toBe(0);
    all('voir-contenu')[0].click();
    fixture.detectChanges();
    expect(all('contenu')[0].textContent).toContain('Présenter les consignes');
    all('voir-contenu')[0].click();
    fixture.detectChanges();
    expect(all('contenu').length).toBe(0);
    expect(standards.importNorm).not.toHaveBeenCalled();
  });

  it("exige le droit d'utiliser le texte, et n'ouvre pas l'IA par défaut", () => {
    expect(component.blockedReason).toContain('Choisissez');
    choose(file());
    expect(submitButton().disabled).toBeTrue();
    expect(component.blockedReason).toContain('droit');
    component.submit();
    expect(standards.importNorm).not.toHaveBeenCalled();

    component.form.controls.rightsConfirmed.setValue(true);
    fixture.detectChanges();
    expect(submitButton().disabled).toBeFalse();
    component.submit();

    expect(standards.importNorm).toHaveBeenCalledOnceWith(jasmine.any(File), true, false);
    expect(snack.open).toHaveBeenCalled();
    expect(dialogRef.close).toHaveBeenCalledOnceWith(true);
  });

  it("transmet la confirmation d'envoi à l'IA quand elle est donnée", () => {
    choose(file());
    component.form.setValue({ rightsConfirmed: true, aiTextAllowed: true });
    component.submit();
    expect(standards.importNorm).toHaveBeenCalledOnceWith(jasmine.any(File), true, true);
  });

  it('dit chaque défaut à sa ligne, et combien ne sont pas affichés', () => {
    standards.previewImport.and.returnValue(of(preview({
      importable: false, issueCount: 250,
      issues: [issue('VALUE_UNKNOWN'), issue('NUMERIC_CODE', { severity: 'WARNING', value: '8.1' }),
        issue('SHEET_MISSING', { line: 0, sheet: 'Norme' })]
    })));
    choose(file());

    const lines = Array.from(all('defauts')[0].querySelectorAll('li'));
    expect(lines[0].textContent).toContain('ligne 4');
    expect(lines[0].textContent).toContain('Bof');
    expect(lines[1].classList).toContain('issues__warning');
    expect(lines[2].textContent).not.toContain('ligne');
    expect(el.textContent).toContain('250');
    expect(component.ready.length).toBe(0);
  });

  it('a une phrase pour chaque code de défaut', () => {
    const codes: NormImportIssueCode[] = ['SHEET_MISSING', 'COLUMN_MISSING', 'VALUE_REQUIRED', 'VALUE_TOO_LONG',
      'VALUE_UNKNOWN', 'CELL_IN_ERROR', 'DUPLICATE_REQUIREMENT', 'TITLE_MISMATCH', 'NO_REQUIREMENT',
      'TOO_MANY_REQUIREMENTS', 'TEXT_TOO_LARGE', 'CODE_ALREADY_USED', 'NUMERIC_CODE'];
    expect(new Set(codes.map(c => component.describe(issue(c)))).size).toBe(codes.length);
  });

  it("importe les classeurs valides l'un après l'autre et garde ouvert ce qui a échoué", () => {
    const first = new Subject<never>();
    standards.importNorm.and.returnValues(first,
      throwError(() => ({ status: 422, error: { issues: [issue('CODE_ALREADY_USED')] } })));
    choose(file('a.xlsx'), file('b.xlsx'));
    component.form.controls.rightsConfirmed.setValue(true);
    component.submit();
    expect(standards.importNorm).toHaveBeenCalledTimes(1);

    first.next({} as never);
    first.complete();

    expect(component.files.map(f => f.state)).toEqual(['IMPORTED', 'INVALID']);
    expect(component.submitting).toBeFalse();
    expect(dialogRef.close).not.toHaveBeenCalled();
    component.cancel();
    expect(dialogRef.close).toHaveBeenCalledOnceWith(true);
  });

  [
    { status: 422, attendu: 'modèle Excel' },
    { status: 403, attendu: 'administrateur' },
    { status: 500, attendu: 'Réessayez' }
  ].forEach(({ status, attendu }) => {
    it(`dit pourquoi un classeur n'est pas passé (${status})`, () => {
      standards.previewImport.and.returnValue(throwError(() => ({ status })));
      choose(file());
      expect(el.querySelector('[role="alert"]')?.textContent).toContain(attendu);
    });
  });

  it("n'envoie pas un classeur retiré avant son tour", () => {
    const slow = new Subject<NormImportPreview>();
    standards.previewImport.and.returnValue(slow);
    choose(file('a.xlsx'), file('b.xlsx'));
    expect(component.blockedReason).toContain('Lecture');

    all('retirer')[1].click();
    slow.next(preview());
    slow.complete();

    expect(standards.previewImport).toHaveBeenCalledTimes(1);
    expect(component.files.length).toBe(1);
  });

  it('propose le modèle, et le dit quand il ne vient pas', () => {
    const click = spyOn(HTMLAnchorElement.prototype, 'click');
    standards.downloadImportTemplate.and.returnValue(of(new Blob(['x'])));
    all('modele')[0].click();
    expect(click).toHaveBeenCalled();

    standards.downloadImportTemplate.and.returnValue(throwError(() => ({ status: 500 })));
    all('modele')[0].click();
    expect(snack.open).toHaveBeenCalled();
  });

  it("fermer sans rien importer ne recharge rien", () => {
    component.cancel();
    expect(dialogRef.close).toHaveBeenCalledOnceWith(false);
  });
});
