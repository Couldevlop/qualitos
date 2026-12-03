import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../../shared/shared.module';
import { UiModule } from '../../shared/ui/ui.module';
import { UserPickerModule } from '../../shared/user-picker/user-picker.module';
import { FmeaDetailComponent } from './pages/fmea-detail/fmea-detail.component';
import { FmeaEditDialogComponent } from './pages/fmea-edit-dialog/fmea-edit-dialog.component';
import { FmeaListComponent } from './pages/fmea-list/fmea-list.component';
import { FmeaCreateModule } from './fmea-create.module';
import { FmeaItemModule } from './fmea-item.module';
import { FmeaReferenceModule } from './fmea-reference.module';

const routes: Routes = [
  { path: '', component: FmeaListComponent },
  { path: ':id', component: FmeaDetailComponent }
];

@NgModule({
  declarations: [
    FmeaListComponent,
    FmeaDetailComponent,
    FmeaEditDialogComponent
  ],
  imports: [SharedModule, UiModule, UserPickerModule, FmeaCreateModule, FmeaItemModule, FmeaReferenceModule,
            RouterModule.forChild(routes)]
})
export class FmeaModule {}
