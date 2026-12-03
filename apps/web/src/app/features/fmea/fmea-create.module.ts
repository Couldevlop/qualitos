import { NgModule } from '@angular/core';

import { SharedModule } from '../../shared/shared.module';
import { UiModule } from '../../shared/ui/ui.module';
import {
  FmeaCreateDialogComponent
} from './pages/fmea-create-dialog/fmea-create-dialog.component';

/**
 * La création d'un projet FMEA, isolée dans son propre module.
 *
 * <p>Elle s'ouvre depuis DEUX endroits : la liste des projets FMEA, où l'auteur
 * choisit son type, et l'onglet PFMEA d'un produit, où le type est imposé et le
 * produit rattaché d'emblée. Sans ce module, la fiche produit aurait dû importer
 * tout le module FMEA — ses routes comprises — pour un seul dialogue, et son
 * chargement différé n'aurait plus rien différé.
 *
 * <p>Même découpage que {@link FmeaReferenceModule} et {@link FmeaItemModule},
 * pour la même raison et non par habitude.
 */
@NgModule({
  declarations: [FmeaCreateDialogComponent],
  imports: [SharedModule, UiModule],
  exports: [FmeaCreateDialogComponent]
})
export class FmeaCreateModule {}
