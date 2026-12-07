import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';

import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import {
  NcEightDExportChoix,
  NcEightDExportDialogComponent,
  NcEightDExportDialogData
} from './nc-eightd-export-dialog.component';

/**
 * LA FENÊTRE QUI REMPLACE TROIS BOUTONS.
 *
 * <p>Ce qui est vérifié : les deux sorties rendent bien ce qu'elles annoncent,
 * et la version finale ne part pas quand elle est impossible — son motif
 * restant lisible, puisque c'est lui qui dit le geste à faire.
 */
describe('NcEightDExportDialogComponent', () => {

  let fixture: ComponentFixture<NcEightDExportDialogComponent>;
  let component: NcEightDExportDialogComponent;
  let ref: jasmine.SpyObj<MatDialogRef<NcEightDExportDialogComponent, NcEightDExportChoix>>;

  async function monter(data: Partial<NcEightDExportDialogData> = {}): Promise<void> {
    ref = jasmine.createSpyObj('MatDialogRef', ['close']);
    await TestBed.configureTestingModule({
      declarations: [NcEightDExportDialogComponent],
      imports: [SharedModule, UiModule, NoopAnimationsModule],
      providers: [
        { provide: MatDialogRef, useValue: ref },
        {
          provide: MAT_DIALOG_DATA,
          useValue: {
            reference: 'Int-NC-2026-0009', finaleDisponible: true, partiel: false, ...data
          } as NcEightDExportDialogData
        }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(NcEightDExportDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  function un(test: string): HTMLElement | null {
    return (fixture.nativeElement as HTMLElement).querySelector('[data-test="' + test + '"]');
  }

  it('rend le brouillon quand on le choisit', async () => {
    await monter();

    (un('export-brouillon') as HTMLElement).click();

    expect(ref.close).toHaveBeenCalledWith('BROUILLON');
  });

  it('rend la version finale quand elle est possible', async () => {
    await monter({ finaleDisponible: true });

    (un('export-finale') as HTMLElement).click();

    expect(ref.close).toHaveBeenCalledWith('FINALE');
  });

  /**
   * UN CLIC QUI NE FAIT RIEN VAUT MIEUX QU'UN APPEL QUE LE SERVEUR REPOUSSERA :
   * la fenêtre a déjà dit pourquoi, et le motif reste à l'écran.
   */
  it('ne rend rien et garde son motif quand la version finale est impossible', async () => {
    await monter({ finaleDisponible: false });

    (un('export-finale') as HTMLElement).click();

    expect(ref.close).not.toHaveBeenCalled();
    expect(un('export-finale-motif')?.textContent).toContain('clos');
  });

  /** Le document partiel s'annonce AVANT d'être figé, pas après. */
  it('prévient que le document final sera marqué partiel', async () => {
    await monter({ partiel: true });

    expect(un('export-finale-partiel')?.textContent).toContain('partiel');
  });

  it('ne rend rien si l’on renonce', async () => {
    await monter();

    component.renoncer();

    expect(ref.close).toHaveBeenCalledWith(undefined);
  });
});
