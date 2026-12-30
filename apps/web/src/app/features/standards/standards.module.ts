import { NgModule } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DateAdapter, MatNativeDateModule } from '@angular/material/core';
import { QosDateAdapter } from '../../shared/date/qos-date-adapter';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../../shared/shared.module';
import { UiModule } from '../../shared/ui/ui.module';
import { UserPickerModule } from '../../shared/user-picker/user-picker.module';
import { StandardsSuggestionsSharedModule } from '../standards-suggestions/standards-suggestions-shared.module';
import { ProcedureCreateDialogComponent } from './pages/procedure-create-dialog/procedure-create-dialog.component';
import { NormImportDialogComponent } from './pages/norm-import-dialog/norm-import-dialog.component';
import { StandardsListComponent } from './pages/standards-list/standards-list.component';
import { RequirementProposalsComponent } from './components/requirement-proposals/requirement-proposals.component';
import { SharedStandardsComponent } from './components/shared-standards/shared-standards.component';
import { StandardsDetailComponent } from './pages/standards-detail/standards-detail.component';
import { TreeNodeDialogComponent } from './pages/tree-node-dialog/tree-node-dialog.component';

const routes: Routes = [
  { path: '', component: StandardsListComponent },
  { path: 'adoptions/:id', component: StandardsDetailComponent }
];

@NgModule({
  declarations: [
    StandardsListComponent, StandardsDetailComponent, RequirementProposalsComponent, SharedStandardsComponent,
    ProcedureCreateDialogComponent, NormImportDialogComponent, TreeNodeDialogComponent
  ],
  // UiModule fournit qos-form-dialog, dont vivent les deux boîtes de saisie.
  // Le calendrier porte l'échéance des étapes de la roadmap ; `MatNativeDateModule`
  // prend la langue du build via `LOCALE_ID`. Le sélecteur d'annuaire y désigne
  // le responsable : une personne, jamais un texte libre.
  imports: [
    SharedModule, UiModule, FormsModule, UserPickerModule, StandardsSuggestionsSharedModule,
    MatDatepickerModule, MatNativeDateModule, RouterModule.forChild(routes)
  ],
  // L'adaptateur de date du produit remplace celui de `MatNativeDateModule`,
  // qui ne sait pas RELIRE ce qu'il affiche : il s'en remet a `Date.parse`, qui
  // ne connait que l'ordre americain. Une date tapee au clavier etait refusee
  // en francais, et pire, lue a l'envers quand les deux lectures etaient
  // possibles. Chaque module differe ayant son propre injecteur, la
  // substitution se pose ici et non a la racine, ou elle serait perdante.
  providers: [{ provide: DateAdapter, useClass: QosDateAdapter }],
})
export class StandardsModule {}
