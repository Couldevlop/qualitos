import { NgModule } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../../shared/shared.module';
import { UiModule } from '../../shared/ui/ui.module';
import { SuggestionsPageComponent } from './pages/suggestions-page/suggestions-page.component';
import { StandardsSuggestionsSharedModule } from './standards-suggestions-shared.module';

const routes: Routes = [
  { path: '', component: SuggestionsPageComponent }
];

@NgModule({
  declarations: [SuggestionsPageComponent],
  imports: [SharedModule, UiModule, FormsModule, StandardsSuggestionsSharedModule, RouterModule.forChild(routes)]
})
export class StandardsSuggestionsModule {}
