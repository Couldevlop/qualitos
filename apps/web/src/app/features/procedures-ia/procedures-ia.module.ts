import { NgModule } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../../shared/shared.module';
import { UserPickerModule } from '../../shared/user-picker/user-picker.module';
import { ProcedureEditorComponent } from './components/procedure-editor/procedure-editor.component';
import { ProcedurePublishDialogComponent } from './components/procedure-publish-dialog/procedure-publish-dialog.component';
import { ProcedureSignaturesComponent } from './components/procedure-signatures/procedure-signatures.component';
import { ProcedureWindowComponent } from './components/procedure-window/procedure-window.component';
import { ProceduresIaHomeComponent } from './pages/procedures-ia-home/procedures-ia-home.component';
import { ProcEditableDirective } from './procedure-editable.directive';

const routes: Routes = [
  { path: '', component: ProceduresIaHomeComponent }
];

/**
 * Analyses IA › Nouveau processus : génération d'une procédure documentée par
 * l'IA, relecture section par section, signatures et versement à la GED.
 * Chargé à la demande : un client qui n'ouvre pas l'écran n'en télécharge rien.
 */
@NgModule({
  declarations: [
    ProceduresIaHomeComponent,
    ProcedureWindowComponent,
    ProcedureEditorComponent,
    ProcedureSignaturesComponent,
    ProcedurePublishDialogComponent,
    ProcEditableDirective
  ],
  imports: [FormsModule, SharedModule, UserPickerModule, RouterModule.forChild(routes)]
})
export class ProceduresIaModule {}
