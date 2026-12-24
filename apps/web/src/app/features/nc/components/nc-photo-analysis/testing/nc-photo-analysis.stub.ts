import { Component, Input, NgModule } from '@angular/core';

import { NcPhoto } from '../../../nc.types';

/**
 * Doublure de l'analyse des photos, pour les bancs de la fiche d'écart : le
 * composant a le sien, et les mêmes entrées.
 */
@Component({
  selector: 'qos-nc-photo-analysis',
  template: '',
  standalone: false
})
export class NcPhotoAnalysisStubComponent {
  @Input() ncId = '';
  @Input() photos: NcPhoto[] | null = [];
}

@NgModule({
  declarations: [NcPhotoAnalysisStubComponent],
  exports: [NcPhotoAnalysisStubComponent]
})
export class NcPhotoAnalysisStubModule {}
