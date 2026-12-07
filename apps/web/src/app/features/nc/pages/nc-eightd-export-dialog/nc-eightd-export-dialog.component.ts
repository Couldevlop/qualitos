import { Component, Inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';

/** Ce que la fenêtre doit savoir pour présenter les deux sorties. */
export interface NcEightDExportDialogData {
  /** La référence de l'écart, pour que la fenêtre dise de quel rapport il s'agit. */
  reference: string;
  /**
   * La version finale est-elle possible ? Le rapport ne s'émet qu'une fois
   * l'écart clos : c'est la clôture qui arrête le contenu.
   */
  finaleDisponible: boolean;
  /** Des disciplines sont vides : le document final portera la mention « partiel ». */
  partiel: boolean;
}

/** Ce qu'elle rend : la sortie choisie, ou rien si on renonce. */
export type NcEightDExportChoix = 'BROUILLON' | 'FINALE';

/**
 * DEUX SORTIES POUR UN RAPPORT, ET UN SEUL BOUTON POUR LES ATTEINDRE.
 *
 * <p>La barre portait trois gestes voisins — « Émettre », « Enregistrer en
 * PDF », « Exporter » — dont deux produisaient un document et un le figeait.
 * Il fallait connaître le modèle pour savoir lequel prendre, et le plus
 * engageant des trois, celui qui signe et ancre, était offert au même rang que
 * les autres.
 *
 * <p>La question posée ici est celle que l'utilisateur se pose vraiment : ce
 * document, c'est pour relire ou pour opposer ? Le brouillon ne décide de
 * rien et peut se refaire autant qu'on veut ; la version finale fige le
 * contenu, signe son empreinte et l'ancre — elle ne se reprend pas, et la
 * fenêtre le dit avant le clic, pas après.
 */
@Component({
  selector: 'qos-nc-eightd-export-dialog',
  templateUrl: './nc-eightd-export-dialog.component.html',
  styleUrls: ['./nc-eightd-export-dialog.component.scss'],
  standalone: false
})
export class NcEightDExportDialogComponent {

  constructor(
    public readonly dialogRef: MatDialogRef<NcEightDExportDialogComponent, NcEightDExportChoix>,
    @Inject(MAT_DIALOG_DATA) public readonly data: NcEightDExportDialogData
  ) {}

  brouillon(): void { this.dialogRef.close('BROUILLON'); }

  /**
   * La version finale ne part pas si elle est impossible : la fenêtre a déjà
   * dit pourquoi, et un clic qui ne fait rien vaut mieux qu'un appel que le
   * serveur repoussera sans que l'écran l'explique.
   */
  finale(): void {
    if (!this.data.finaleDisponible) { return; }
    this.dialogRef.close('FINALE');
  }

  renoncer(): void { this.dialogRef.close(undefined); }
}
