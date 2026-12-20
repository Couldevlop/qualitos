import { NgModule } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';

import { SharedModule } from '../../shared/shared.module';
import { SuggestionCardComponent } from './components/suggestion-card/suggestion-card.component';

/**
 * La carte de détail d'une suggestion, partagée : l'écran « Suggestions de preuves »
 * et l'espace d'une norme (« Mes preuves ») montrent la même chose, et la même
 * décision s'y prend.
 */
@NgModule({
  declarations: [SuggestionCardComponent],
  imports: [SharedModule, FormsModule, RouterModule],
  exports: [SuggestionCardComponent]
})
export class StandardsSuggestionsSharedModule {}
