import { Component, Inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

/** Une colonne proposée au choix : son code, le mot qu'on lit, et si elle part. */
export interface ColumnChoice {
  /** Le code attendu par le serveur — jamais affiché. */
  code: string;
  /** Le libellé, dans la langue de qui regarde. C'est lui qui ira en en-tête. */
  label: string;
  /** Cochée à l'ouverture ? */
  selected: boolean;
}

/** Ce que la fenêtre doit savoir. */
export interface ColumnPickerDialogData {
  /** Le titre : il dit ce qu'on extrait, pas seulement qu'on extrait. */
  title: string;
  /**
   * Ce que l'extraction couvre, dit AVANT le clic.
   *
   * <p>Il vient de l'appelant parce que seul lui le sait : un bouton pose
   * au-dessus d'une liste filtree laisse croire qu'il sort tout le registre, et
   * la phrase qui le dementit n'est pas la meme pour des ecarts et pour des
   * fournisseurs.
   */
  hint?: string;
  /** Les colonnes, dans l'ordre où on les propose. */
  columns: ColumnChoice[];
}

/**
 * CHOISIR LES COLONNES AVANT D'EXTRAIRE.
 *
 * <p>Une extraction sans choix rend soit trop — dix-sept colonnes dont on n'en
 * lit que quatre —, soit trop peu. Et ce qu'on veut dans le fichier dépend de
 * qui va le lire : un client veut la référence, le lot et la date ; la
 * direction veut la gravité et les délais.
 *
 * <p>Elle est GÉNÉRIQUE : elle ne connaît ni les écarts ni les fournisseurs,
 * seulement des codes et des mots. Deux listes s'en servent, et une troisième
 * n'aura rien à recopier.
 *
 * <p>LES LIBELLÉS VIENNENT DE L'APPELANT, parce que c'est lui qui les a dans la
 * bonne langue — et ce sont EXACTEMENT ceux que le serveur écrira en en-tête du
 * classeur. Ce que l'on coche ici est donc ce que l'on relira là-bas, mot pour
 * mot.
 */
@Component({
  selector: 'qos-column-picker-dialog',
  templateUrl: './column-picker-dialog.component.html',
  styleUrls: ['./column-picker-dialog.component.scss'],
  standalone: false
})
export class ColumnPickerDialogComponent {

  /** Une copie : renoncer ne doit rien changer à l'écran qui a ouvert la fenêtre. */
  readonly columns: ColumnChoice[];

  constructor(
    private readonly ref: MatDialogRef<ColumnPickerDialogComponent, string[]>,
    @Inject(MAT_DIALOG_DATA) readonly data: ColumnPickerDialogData
  ) {
    this.columns = data.columns.map(c => ({ ...c }));
  }

  get total(): number {
    return this.columns.length;
  }

  get chosen(): number {
    return this.columns.filter(c => c.selected).length;
  }

  /**
   * Rien de coché : le bouton s'éteint, et la fenêtre DIT pourquoi.
   *
   * <p>Un bouton éteint sans explication se lit comme une panne. Le serveur
   * refuse aussi ce cas — l'écran n'est pas la seule garde, il est seulement
   * celle qui évite l'aller-retour.
   */
  get vide(): boolean {
    return this.chosen === 0;
  }

  bascule(colonne: ColumnChoice): void {
    colonne.selected = !colonne.selected;
  }

  toutCocher(): void {
    this.columns.forEach(c => (c.selected = true));
  }

  toutDecocher(): void {
    this.columns.forEach(c => (c.selected = false));
  }

  extraire(): void {
    if (this.vide) { return; }
    this.ref.close(this.columns.filter(c => c.selected).map(c => c.code));
  }

  annuler(): void {
    this.ref.close(undefined);
  }
}
