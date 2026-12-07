import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';

import { SharedModule } from '../../shared.module';
import { UiModule } from '../ui.module';
import {
  ColumnChoice,
  ColumnPickerDialogComponent,
  ColumnPickerDialogData
} from './column-picker-dialog.component';

/**
 * La fenêtre de choix des colonnes.
 *
 * <p>Ce qui compte ici : elle ne peut pas rendre une liste vide — le classeur
 * serait sans colonne —, et elle ne modifie pas la liste que l'appelant lui a
 * confiée tant qu'on n'a pas validé. Renoncer doit rendre `undefined`, jamais
 * un tableau vide qu'un appelant prendrait pour « extraire sans colonne ».
 */
describe('ColumnPickerDialogComponent', () => {
  let fixture: ComponentFixture<ColumnPickerDialogComponent>;
  let component: ColumnPickerDialogComponent;
  let dialogRef: jasmine.SpyObj<MatDialogRef<ColumnPickerDialogComponent, string[]>>;
  let data: ColumnPickerDialogData;

  function colonnes(): ColumnChoice[] {
    return [
      { code: 'REFERENCE', label: 'Référence', selected: true },
      { code: 'TITLE', label: 'Titre', selected: true },
      { code: 'DESCRIPTION', label: 'Description', selected: false }
    ];
  }

  function build(over: Partial<ColumnPickerDialogData> = {}): void {
    data = { title: 'Colonnes à extraire', columns: colonnes(), ...over };
    TestBed.resetTestingModule();
    dialogRef = jasmine.createSpyObj<MatDialogRef<ColumnPickerDialogComponent, string[]>>(
      'MatDialogRef', ['close']);

    TestBed.configureTestingModule({
      imports: [SharedModule, UiModule, NoopAnimationsModule],
      providers: [
        { provide: MatDialogRef, useValue: dialogRef },
        { provide: MAT_DIALOG_DATA, useValue: data }
      ]
    });

    fixture = TestBed.createComponent(ColumnPickerDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  function texte(): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  it('ouvre sur les colonnes cochees par l appelant, et les compte', () => {
    build();

    expect(component.total).toBe(3);
    expect(component.chosen).toBe(2);
    expect(component.vide).toBeFalse();
  });

  it('TRAVAILLE SUR UNE COPIE : renoncer ne change rien a la liste de l appelant', () => {
    build();

    component.toutDecocher();
    component.annuler();

    expect(data.columns.map(c => c.selected)).toEqual([true, true, false]);
    expect(dialogRef.close).toHaveBeenCalledWith(undefined);
  });

  it('rend les codes coches, et eux seuls', () => {
    build();

    component.extraire();

    expect(dialogRef.close).toHaveBeenCalledWith(['REFERENCE', 'TITLE']);
  });

  it('une case basculee entre dans le resultat', () => {
    build();

    component.bascule(component.columns[2]);
    component.extraire();

    expect(dialogRef.close).toHaveBeenCalledWith(['REFERENCE', 'TITLE', 'DESCRIPTION']);
  });

  it('RIEN DE COCHE NE S EXTRAIT PAS : le bouton est inerte, et la raison est ecrite', () => {
    build();

    component.toutDecocher();
    fixture.detectChanges();

    expect(component.vide).toBeTrue();
    expect(texte()).toContain('Cochez au moins une colonne');

    component.extraire();
    expect(dialogRef.close).not.toHaveBeenCalled();
  });

  it('tout cocher prend toutes les colonnes', () => {
    build();

    component.toutDecocher();
    component.toutCocher();
    component.extraire();

    expect(dialogRef.close).toHaveBeenCalledWith(['REFERENCE', 'TITLE', 'DESCRIPTION']);
  });

  it('affiche le titre que l appelant donne : lui seul sait ce qu on extrait', () => {
    build({ title: 'Colonnes des NC fournisseurs' });

    expect(texte()).toContain('Colonnes des NC fournisseurs');
  });

  it('les libelles affiches sont ceux de l appelant, pas des codes', () => {
    build();

    expect(texte()).toContain('Référence');
    expect(texte()).not.toContain('REFERENCE');
  });
});
