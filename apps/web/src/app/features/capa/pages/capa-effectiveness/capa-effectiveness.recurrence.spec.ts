import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';

import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { CapaService } from '../../capa.service';
import {
  CapaEffectivenessSummary, RecurrenceMeasureRow, RecurrenceMeasureSummary
} from '../../capa.types';
import {
  CapaEvaluationBoardComponent
} from '../../components/capa-evaluation-board/capa-evaluation-board.component';
import { CapaEffectivenessComponent } from './capa-effectiveness.component';

/**
 * LA MESURE PAR RÉCIDIVE DÉCLARÉE.
 *
 * <p>Ce que l'écran doit tenir : les colonnes de la spécification, et la
 * contrainte de réponse — « avant » ne laisse cocher que « oui », « après » que
 * « non ». Les cases grisées ne sont qu'un reflet : la règle est au serveur, et
 * c'est lui qui publie ce qui est cochable.
 */
describe('CapaEffectivenessComponent — mesure par récidive', () => {

  const AVANT: RecurrenceMeasureRow = {
    capaId: 'c-1', title: 'Reprise de l\'outil de finition', status: 'CLOSED',
    closedAt: '2026-06-30T10:00:00Z',
    sourceNcId: 'nc-1', sourceNcReference: 'Ext-NC-2026-0003',
    sourceNcTitle: 'Cote hors tolérance',
    recurrences: [{ ncId: 'nc-9', reference: 'Ext-NC-2026-0019', title: 'La même cote',
      manufacturedOn: '2026-03-17', timing: 'BEFORE_CLOSURE' }],
    recurrenceCount: 2, timings: ['BEFORE_CLOSURE'],
    recurrenceBeforeClosure: true, recurrenceAfterClosure: false,
    recordable: true, answerableYes: true, answerableNo: false
  };

  const APRES: RecurrenceMeasureRow = {
    ...AVANT, capaId: 'c-2', title: 'Changement de gamme',
    recurrences: [{ ncId: 'nc-10', reference: 'Ext-NC-2026-0020', title: 'La même cote',
      manufacturedOn: '2026-09-02', timing: 'AFTER_CLOSURE' }],
    timings: ['AFTER_CLOSURE'],
    recurrenceBeforeClosure: false, recurrenceAfterClosure: true,
    recordable: true, answerableYes: false, answerableNo: true
  };

  const SANS: RecurrenceMeasureRow = {
    ...AVANT, capaId: 'c-3', title: 'Sans récidive', recurrences: [],
    recurrenceCount: 0, timings: [],
    recurrenceBeforeClosure: false, recurrenceAfterClosure: false,
    recordable: true, answerableYes: true, answerableNo: true
  };

  let fixture: ComponentFixture<CapaEffectivenessComponent>;
  let component: CapaEffectivenessComponent;
  let service: jasmine.SpyObj<CapaService>;
  let snack: jasmine.SpyObj<MatSnackBar>;

  function mesure(rows: RecurrenceMeasureRow[]): RecurrenceMeasureSummary {
    return {
      total: rows.length,
      withRecurrenceAfterClosure: rows.filter(r => r.recurrenceAfterClosure).length,
      rows
    };
  }

  beforeEach(async () => {
    TestBed.resetTestingModule();
    service = jasmine.createSpyObj<CapaService>('CapaService',
      ['effectiveness', 'evaluationBoard', 'recurrenceMeasure',
       'confirmRecurrenceEffectiveness']);
    service.effectiveness.and.returnValue(of({
      windowMonths: 6, measured: 0, inObservation: 0, notMeasurable: 0,
      averageRatePercent: undefined, aggravated: 0, declaredButFailed: 0,
      truncated: false, rows: []
    } as CapaEffectivenessSummary));
    service.evaluationBoard.and.returnValue(of({
      effectiveRatePercent: undefined, evaluated: 0, awaitingEvaluation: 0,
      stillOpen: 0, reopened: 0, partial: 0, missingCriterion: 0,
      total: 0, truncated: false, rows: []
    }));
    service.recurrenceMeasure.and.returnValue(of(mesure([])));
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);

    await TestBed.configureTestingModule({
      declarations: [CapaEffectivenessComponent, CapaEvaluationBoardComponent],
      imports: [SharedModule, UiModule, MatButtonToggleModule, RouterTestingModule,
        NoopAnimationsModule],
  
      providers: [
        { provide: CapaService, useValue: service },
        { provide: MatSnackBar, useValue: snack },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap({}) } }
        }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(CapaEffectivenessComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('ne charge la mesure QU\'À l\'ouverture de son onglet', () => {
    expect(service.recurrenceMeasure)
      .withContext('deux requetes pour un onglet qu\'on ne regarde pas est un cout pour tous')
      .not.toHaveBeenCalled();

    component.onTabChange(1);

    expect(service.recurrenceMeasure).toHaveBeenCalledTimes(1);
  });

  it('un dossier encore en cours PARAIT, en disant pourquoi il est grise', () => {
    const enCours: RecurrenceMeasureRow = {
      ...APRES, capaId: 'c-4', status: 'IN_PROGRESS', closedAt: undefined,
      recordable: false, answerableYes: false, answerableNo: false
    };
    service.recurrenceMeasure.and.returnValue(of(mesure([enCours])));
    component.onTabChange(1);
    fixture.detectChanges();

    // Une case grisee sans raison se lit comme une panne. La specification
    // demande TOUS LES STATUTS : la ligne parait donc, et elle s'explique.
    expect(fixture.nativeElement
      .querySelector('[data-test="recidive-non-enregistrable"]')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('[data-test="recidive-oui"] input').disabled)
      .toBeTrue();
    expect(fixture.nativeElement.querySelector('[data-test="recidive-non"] input').disabled)
      .toBeTrue();
    expect(fixture.nativeElement.textContent).toContain('Pas encore clôturée');
  });

  it('ne la recharge pas quand on revient sur l\'onglet', () => {
    component.onTabChange(1);
    component.onTabChange(0);
    component.onTabChange(1);

    expect(service.recurrenceMeasure).toHaveBeenCalledTimes(1);
  });

  it('affiche les colonnes de la spécification', () => {
    service.recurrenceMeasure.and.returnValue(of(mesure([AVANT])));
    component.onTabChange(1);
    fixture.detectChanges();

    const texte = fixture.nativeElement.textContent as string;
    expect(texte).toContain('Reprise de l\'outil de finition');
    // L'ecart d'origine, nomme par sa reference ET son titre.
    expect(texte).toContain('Ext-NC-2026-0003');
    expect(texte).toContain('Cote hors tolérance');
    // L'ecart recidivant et son jour de fabrication.
    expect(texte).toContain('Ext-NC-2026-0019');
    expect(texte).toContain('17/03/2026');
    expect(fixture.nativeElement.querySelector('[data-test="recidive-compte"]').textContent)
      .withContext('les recidives recues du meme type : les cochees plus l\'actuelle')
      .toContain('2');
  });

  it('les colonnes suivent l’ordre de la spécification', () => {
    // L'ORDRE EST UNE EXIGENCE, pas une presentation. Il a ete releve a la
    // POSITION des formes de la diapositive, et non a l'ordre du texte
    // extrait du fichier : celui-ci suit l'ordre interne des formes et ne dit
    // rien de leur place a l'ecran. S'y fier faisait commencer le tableau par
    // la date, la ou la specification commence par le dossier dont on parle.
    expect(component.recurrenceColumns).toEqual([
      'capa', 'sourceNc', 'recurrences', 'closedAt',
      'count', 'before', 'after', 'confirm'
    ]);
  });

  it('« avant » et « après » sont deux colonnes, cochées ou non', () => {
    service.recurrenceMeasure.and.returnValue(of(mesure([SANS])));
    component.onTabChange(1);
    fixture.detectChanges();

    // Le PPT demande « ☐ ou ☒ ». Une cellule vide n'aurait pas distingue
    // « repondu non » de « pas renseigne ».
    expect(fixture.nativeElement.querySelector('[data-test="recidive-avant-non"]')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('[data-test="recidive-apres-non"]')).not.toBeNull();
  });

  it('« avant » ne laisse cocher que « oui »', () => {
    service.recurrenceMeasure.and.returnValue(of(mesure([AVANT])));
    component.onTabChange(1);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-test="recidive-avant"]')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('[data-test="recidive-oui"] input').disabled).toBeFalse();
    expect(fixture.nativeElement.querySelector('[data-test="recidive-non"] input').disabled)
      .withContext('une recidive anterieure ne met pas la CAPA en cause')
      .toBeTrue();
  });

  it('« après » ne laisse cocher que « non », et annonce l\'inefficacité', () => {
    service.recurrenceMeasure.and.returnValue(of(mesure([APRES])));
    component.onTabChange(1);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-test="recidive-apres"]')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('[data-test="recidive-oui"] input').disabled).toBeTrue();
    expect(fixture.nativeElement.querySelector('[data-test="recidive-non"] input').disabled).toBeFalse();
    expect(fixture.nativeElement.textContent).toContain('inefficace');
  });

  it('sans récidive, les deux réponses restent ouvertes', () => {
    service.recurrenceMeasure.and.returnValue(of(mesure([SANS])));
    component.onTabChange(1);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-test="recidive-oui"] input').disabled).toBeFalse();
    expect(fixture.nativeElement.querySelector('[data-test="recidive-non"] input').disabled).toBeFalse();
  });

  it('envoie la réponse et relit les DEUX onglets', () => {
    service.recurrenceMeasure.and.returnValue(of(mesure([APRES])));
    service.confirmRecurrenceEffectiveness.and.returnValue(of(undefined));
    component.onTabChange(1);
    const mesuresAvant = service.recurrenceMeasure.calls.count();
    const evaluationsAvant = service.evaluationBoard.calls.count();

    component.confirmEffectiveness(APRES, false);

    expect(service.confirmRecurrenceEffectiveness)
      .toHaveBeenCalledWith(APRES.capaId, false);
    expect(service.recurrenceMeasure.calls.count()).toBeGreaterThan(mesuresAvant);
    // LE TABLEAU DES EVALUATIONS CHARGE SA LISTE UNE SEULE FOIS, a son
    // ngOnInit : sans ce renvoi, la meme CAPA s'y lisait « efficace » pendant
    // qu'ici elle venait d'etre dementie.
    expect(service.evaluationBoard.calls.count())
      .withContext("l'onglet voisin montrerait sinon l'etat d'avant la reponse")
      .toBeGreaterThan(evaluationsAvant);
    expect(component.confirming).toBeUndefined();
  });

  it("la case « oui » part cochée, et « non » ne l'est jamais", () => {
    service.recurrenceMeasure.and.returnValue(of(mesure([SANS])));
    component.onTabChange(1);
    fixture.detectChanges();

    // Le perimetre du tableau est celui des dossiers deja repondus « oui » :
    // une case vide laisserait croire que rien n'a ete prononce.
    expect(fixture.nativeElement.querySelector('[data-test="recidive-oui"] input').checked)
      .toBeTrue();
    expect(fixture.nativeElement.querySelector('[data-test="recidive-non"] input').checked)
      .toBeFalse();
  });

  it('la cellule « Récidives » de la mesure sur fenêtre est CONSERVÉE', () => {
    service.effectiveness.and.returnValue(of({
      windowMonths: 6, measured: 1, inObservation: 0, notMeasurable: 0,
      averageRatePercent: 0, aggravated: 1, declaredButFailed: 1,
      truncated: false,
      rows: [{
        capaId: APRES.capaId, title: APRES.title, criticity: 'MAJOR',
        closedAt: APRES.closedAt, status: 'MEASURED',
        occurrencesBefore: 3, occurrencesAfter: 5, aggravated: true,
        daysObserved: 180, daysInWindow: 180, declaredEffective: true
      }]
    } as CapaEffectivenessSummary));
    service.recurrenceMeasure.and.returnValue(of(mesure([APRES])));
    fixture = TestBed.createComponent(CapaEffectivenessComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    component.onTabChange(1);
    fixture.detectChanges();

    const cellule = fixture.nativeElement
      .querySelector('[data-test="recidive-compte"]').textContent as string;
    // « 5 / 3 avant » : le comptage sur fenetre, celui que la specification
    // demande de garder.
    expect(cellule).toContain('5');
    expect(cellule).toContain('3');
  });

  it('affiche le refus du serveur, qui dit de quel côté la récidive est née', () => {
    service.recurrenceMeasure.and.returnValue(of(mesure([APRES])));
    service.confirmRecurrenceEffectiveness.and.returnValue(throwError(() => ({
      status: 400,
      // `userMessage` est le canal DECLARE des phrases destinees au lecteur :
      // `detail` n'est jamais affiche, et le serveur pose donc les deux.
      error: {
        detail: 'Une recidive est nee APRES la cloture de la CAPA',
        userMessage: 'Une recidive est nee APRES la cloture de la CAPA'
      }
    })));
    component.onTabChange(1);

    component.confirmEffectiveness(APRES, true);

    // Le refus DIT de quel cote la recidive est nee : sans ce detail, le
    // lecteur ne sait pas pourquoi sa reponse n'a pas ete prise.
    expect(snack.open.calls.mostRecent().args[0] as string).toContain('APRES');
    expect(component.confirming)
      .withContext('un refus rend la main : sinon la ligne resterait bloquee')
      .toBeUndefined();
  });

  it('ne double pas une réponse en cours', () => {
    service.recurrenceMeasure.and.returnValue(of(mesure([APRES])));
    component.onTabChange(1);
    component.confirming = APRES.capaId;

    component.confirmEffectiveness(APRES, false);

    expect(service.confirmRecurrenceEffectiveness).not.toHaveBeenCalled();
  });

  it('dit qu\'il n\'y a rien à démentir quand aucune CAPA n\'a été déclarée efficace', () => {
    component.onTabChange(1);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('rien à démentir');
  });
});
