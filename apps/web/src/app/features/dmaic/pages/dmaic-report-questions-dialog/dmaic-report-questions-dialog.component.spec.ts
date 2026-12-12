import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';

import { SharedModule } from '../../../../shared/shared.module';
import {
  DmaicReportQuestionsDialogComponent,
  ReportQuestionsDialogData
} from './dmaic-report-questions-dialog.component';

const DATA: ReportQuestionsDialogData = {
  phases: [
    { key: 'DEFINE', letter: 'D', title: 'Définir', questions: [
      { code: 'DEF-01', label: 'Quel est le problème ?' },
      { code: 'DEF-02', label: 'Quel est son impact ?' },
      { code: 'DEF-03', label: 'Quel produit ?' }
    ] },
    { key: 'MEASURE', letter: 'M', title: 'Mesurer', questions: [
      { code: 'MES-01', label: 'Moyen de mesure vérifié ?' }
    ] },
    { key: 'IMPROVE', letter: 'I', title: 'Améliorer', questions: [] },
    { key: 'CONTROL', letter: 'C', title: 'Contrôler', questions: [
      { code: 'CTL-01', label: 'Plan de surveillance ?' },
      { code: 'CTL-02', label: 'Efficacité vérifiée ?' }
    ] }
  ]
};

describe('DmaicReportQuestionsDialogComponent', () => {
  let fixture: ComponentFixture<DmaicReportQuestionsDialogComponent>;
  let component: DmaicReportQuestionsDialogComponent;
  let ref: jasmine.SpyObj<MatDialogRef<DmaicReportQuestionsDialogComponent, string[]>>;

  const hote = (): HTMLElement => fixture.nativeElement as HTMLElement;
  const un = (test: string): HTMLElement | null => hote().querySelector(`[data-test="${test}"]`);
  const cases = (phase: string): HTMLInputElement[] =>
    Array.from(hote().querySelectorAll<HTMLInputElement>(`[data-test="questions-${phase}"] input[type="checkbox"]`));
  const clic = (test: string): void => {
    un(test)!.click();
    fixture.detectChanges();
  };

  beforeEach(async () => {
    ref = jasmine.createSpyObj('MatDialogRef', ['close']);
    await TestBed.configureTestingModule({
      declarations: [DmaicReportQuestionsDialogComponent],
      imports: [SharedModule, NoopAnimationsModule],
      providers: [
        { provide: MatDialogRef, useValue: ref },
        { provide: MAT_DIALOG_DATA, useValue: DATA }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(DmaicReportQuestionsDialogComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('pose la question « tout extraire » à chaque phase qui a des questions, réponse Oui par défaut', () => {
    expect(un('phase-DEFINE')).not.toBeNull();
    expect(un('phase-MEASURE')).not.toBeNull();
    expect(un('phase-CONTROL')).not.toBeNull();
    // Une phase sans question n'a rien à choisir : elle ne se montre pas.
    expect(un('phase-IMPROVE')).toBeNull();
    expect(hote().querySelectorAll('[role="radiogroup"]').length).toBe(3);
    expect(un('tout-DEFINE-oui')!.getAttribute('aria-checked')).toBe('true');
    expect(un('tout-DEFINE-non')!.getAttribute('aria-checked')).toBe('false');
    expect(un('questions-DEFINE')).toBeNull();
  });

  it('nomme chaque groupe de choix par sa phase et par la question posée', () => {
    const groupe = un('phase-DEFINE')!.querySelector('[role="radiogroup"]')!;
    const ids = groupe.getAttribute('aria-labelledby')!.split(' ');
    expect(ids.map(id => hote().querySelector('#' + id)!.textContent!.trim()))
      .toEqual([jasmine.stringContaining('Définir'), 'Voulez-vous tout extraire ?']);
    expect(un('phase-DEFINE')!.querySelector('legend')).not.toBeNull();
  });

  it('Oui partout rend le rapport complet', () => {
    clic('questions-extraire');
    expect(ref.close).toHaveBeenCalledWith([]);
  });

  it('Non déplie les questions de la phase, toutes cochées', () => {
    clic('tout-DEFINE-non');
    expect(un('tout-DEFINE-non')!.getAttribute('aria-checked')).toBe('true');
    expect(cases('DEFINE').length).toBe(3);
    expect(cases('DEFINE').every(c => c.checked)).toBeTrue();
    // Les autres phases restent fermées.
    expect(un('questions-CONTROL')).toBeNull();
  });

  it('rend les questions décochées, et seulement celles des phases à Non', () => {
    clic('tout-DEFINE-non');
    cases('DEFINE')[1].click();
    fixture.detectChanges();
    clic('tout-CONTROL-non');
    cases('CONTROL')[0].click();
    cases('CONTROL')[1].click();
    fixture.detectChanges();

    clic('questions-extraire');

    expect(ref.close).toHaveBeenCalledWith(['DEF-02', 'CTL-01', 'CTL-02']);
  });

  it('recocher une question la remet dans le rapport', () => {
    clic('tout-DEFINE-non');
    cases('DEFINE')[0].click();
    fixture.detectChanges();
    cases('DEFINE')[0].click();
    fixture.detectChanges();

    expect(component.excluded).toEqual([]);
  });

  it('revenir à Oui reprend toute la phase', () => {
    clic('tout-DEFINE-non');
    cases('DEFINE')[0].click();
    fixture.detectChanges();
    clic('tout-DEFINE-oui');

    expect(un('questions-DEFINE')).toBeNull();
    expect(component.excluded).toEqual([]);
  });

  it('renoncer n\'extrait rien', () => {
    clic('questions-annuler');
    expect(ref.close).toHaveBeenCalledWith(undefined);
  });

  it('se commande au clavier : les choix sont des boutons natifs', () => {
    const non = un('tout-DEFINE-non') as HTMLButtonElement;
    expect(non.tagName).toBe('BUTTON');
    expect(non.type).toBe('button');
    expect(non.tabIndex).toBe(0);
  });
});
