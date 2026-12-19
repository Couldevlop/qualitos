import { NgModule } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { PersonNameModule } from '../../../shared/person-name/person-name.module';
import { SharedModule } from '../../../shared/shared.module';
import { UiModule } from '../../../shared/ui/ui.module';
import { AiProviderKeysComponent } from '../pages/ai-provider-keys/ai-provider-keys.component';

/**
 * Les clés des fournisseurs d'IA (ADR 0169), pour les deux consoles : celle du
 * client sous « Fournisseur d'IA », celle de l'éditeur sous sa propre entrée.
 * Un module propre, pour que la console de plateforme n'importe pas tout le
 * module d'administration du client pour un seul écran.
 */
@NgModule({
  declarations: [AiProviderKeysComponent],
  imports: [SharedModule, UiModule, FormsModule, PersonNameModule],
  exports: [AiProviderKeysComponent]
})
export class AiProviderKeysModule {}
