import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, throwError } from 'rxjs';

import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { KpisService } from '../../../kpis/kpis.service';
import { KpiPage, KpiResponse } from '../../../kpis/kpis.types';
import { StoryboardService } from '../../storyboard.service';
import { StoryboardPrefillResponse } from '../../storyboard.types';
import { StoryboardComponent, recentMonths } from './storyboard.component';

/**
 * Le storyboard : le mois en MM/AAAA, les KPI choisis qui préremplissent leurs lignes,
 * la saisie manuelle qui reste, et les messages d'erreur de la génération.
 */
describe('StoryboardComponent', () => {
  let fixture: ComponentFixture<StoryboardComponent>;
  let component: StoryboardComponent;
  let storyboard: jasmine.SpyObj<StoryboardService>;
  let kpis: jasmine.SpyObj<KpisService>;
  const hote = (): HTMLElement => fixture.nativeElement as HTMLElement;
  const un = (sel: string) => hote().querySelector<HTMLElement>(`[data-test="${sel}"]`);

  const kpi = (id: string, name: string): KpiResponse => ({
    id, name, code: id, unit: '%', status: 'ACTIVE', direction: 'HIGHER_IS_BETTER', frequency: 'MONTHLY'
  } as KpiResponse);

  const page = (content: KpiResponse[], number: number, totalPages: number): KpiPage =>
    ({ content, number, totalPages, totalElements: content.length, size: 100 } as KpiPage);

  const prefilled: StoryboardPrefillResponse = {
    period: '05/2026',
    points: [
      { kpiId: 'k1', label: 'First Pass Yield', unit: '%', target: '≥ 98', value: '97,4', trend: '+1,2 pt',
        availability: 'MEASURED', readings: 1, frequency: 'MONTHLY' },
      { kpiId: 'k2', label: 'Délai CAPA', unit: 'j', target: '≤ 30', value: null, trend: null,
        availability: 'NO_MEASUREMENT', readings: 0, frequency: 'QUARTERLY' },
      { kpiId: 'k3', label: 'Taux de service', unit: '%', target: null, value: '95,5', trend: 'stable',
        availability: 'MEASURED', readings: 4, frequency: 'WEEKLY' }
    ]
  };

  /** Monte l'écran ; `kpiPages` null : la liste des KPI échoue. */
  async function monter(kpiPages: KpiPage[] | null = [page([kpi('k1', 'First Pass Yield')], 0, 1)]): Promise<void> {
    TestBed.resetTestingModule();
    storyboard = jasmine.createSpyObj<StoryboardService>('StoryboardService', ['generate', 'prefill']);
    kpis = jasmine.createSpyObj<KpisService>('KpisService', ['list']);
    if (kpiPages) {
      kpis.list.and.callFake((p: number) => of(kpiPages[p ?? 0]));
    } else {
      kpis.list.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    }
    await TestBed.configureTestingModule({
      declarations: [StoryboardComponent],
      imports: [SharedModule, UiModule, ReactiveFormsModule, NoopAnimationsModule],
      providers: [
        { provide: StoryboardService, useValue: storyboard },
        { provide: KpisService, useValue: kpis }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(StoryboardComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  beforeEach(async () => {
    await monter();
  });

  it('propose les mois au format MM/AAAA, du plus récent au plus ancien', () => {
    expect(recentMonths(new Date(2026, 0, 15), 3)).toEqual(['01/2026', '12/2025', '11/2025']);
    expect(recentMonths(new Date(2026, 11, 20)).length).toBe(24);
  });

  it('charge toutes les pages de KPI actifs', async () => {
    await monter([page([kpi('k1', 'A')], 0, 2), page([kpi('k2', 'B')], 1, 2)]);
    expect(kpis.list).toHaveBeenCalledWith(0, 100, 'ACTIVE');
    expect(kpis.list).toHaveBeenCalledWith(1, 100, 'ACTIVE');
    expect(component.kpis.map(k => k.id)).toEqual(['k1', 'k2']);
  });

  it('signale l\'absence de KPI actif et l\'échec de leur chargement', async () => {
    await monter([page([], 0, 0)]);
    fixture.detectChanges();
    expect(un('kpis-empty')).not.toBeNull();

    await monter(null);
    fixture.detectChanges();
    expect(component.kpisError).toBeTrue();
    expect(un('kpis-error')).not.toBeNull();
  });

  it('préremplit une ligne par KPI pour le mois choisi, et signale le KPI sans mesure', fakeAsync(() => {
    storyboard.prefill.and.returnValue(of(prefilled));

    component.form.controls.period.setValue('05/2026');
    component.form.controls.kpiIds.setValue(['k1', 'k2', 'k3']);
    tick(300);
    fixture.detectChanges();

    expect(storyboard.prefill).toHaveBeenCalledTimes(1);
    expect(storyboard.prefill).toHaveBeenCalledWith({ period: '05/2026', kpiIds: ['k1', 'k2', 'k3'] });
    expect(component.points.length).toBe(3);
    expect(component.pointGroup(0).value).toEqual(jasmine.objectContaining({
      label: 'First Pass Yield', value: '97,4', unit: '%', trend: '+1,2 pt', target: '≥ 98'
    }));
    expect(component.pointGroup(1).value.value).toBe('');
    expect(component.isUnmeasured(1)).toBeTrue();
    expect(component.readingsOf(2)).toBe(4);
    expect(un('unmeasured')).not.toBeNull();
    expect(un('row-unmeasured')).not.toBeNull();
    expect(un('row-average')).not.toBeNull();
    // Une ligne sans valeur bloque la génération : rien n'est inventé, rien n'est retiré en silence.
    expect(component.form.invalid).toBeTrue();

    // Une fois la valeur saisie, l'alerte tombe.
    component.pointGroup(1).patchValue({ value: '28' });
    fixture.detectChanges();
    expect(component.isUnmeasured(1)).toBeFalse();
    expect(component.unmeasuredCount).toBe(0);
    expect(un('unmeasured')).toBeNull();
    expect(component.form.valid).toBeTrue();
  }));

  it('ajouter un KPI garde les corrections faites sur les autres ; changer de mois les remplace', fakeAsync(() => {
    storyboard.prefill.and.returnValue(of({ period: '05/2026', points: prefilled.points.slice(0, 2) }));
    component.form.controls.period.setValue('05/2026');
    component.form.controls.kpiIds.setValue(['k1', 'k2']);
    tick(300);
    component.pointGroup(0).patchValue({ value: '98,1' });
    component.pointGroup(1).patchValue({ value: '28' });

    storyboard.prefill.and.returnValue(of(prefilled));
    component.form.controls.kpiIds.setValue(['k1', 'k2', 'k3']);
    tick(300);
    expect(component.points.length).toBe(3);
    expect(component.pointGroup(0).value.value).toBe('98,1');
    expect(component.pointGroup(1).value.value).toBe('28');
    expect(component.pointGroup(2).value.value).toBe('95,5');

    storyboard.prefill.and.returnValue(of({ ...prefilled, period: '04/2026' }));
    component.form.controls.period.setValue('04/2026');
    tick(300);
    expect(component.pointGroup(0).value.value).toBe('97,4');
    expect(component.pointGroup(1).value.value).toBe('');
  }));

  it('garde les lignes saisies à la main, et retire celles des KPI désélectionnés', fakeAsync(() => {
    component.pointGroup(0).patchValue({ label: 'Manuel', value: '3' });
    storyboard.prefill.and.returnValue(of(prefilled));
    component.form.controls.period.setValue('05/2026');
    component.form.controls.kpiIds.setValue(['k1', 'k2', 'k3']);
    tick(300);
    expect(component.points.length).toBe(4);
    // Les lignes restent modifiables.
    component.pointGroup(0).patchValue({ value: '98' });
    expect(component.pointGroup(0).value.value).toBe('98');

    component.form.controls.kpiIds.setValue([]);
    tick(300);
    expect(storyboard.prefill).toHaveBeenCalledTimes(1);
    expect(component.points.length).toBe(1);
    expect(component.pointGroup(0).value.label).toBe('Manuel');
  }));

  it('retirer une ligne de KPI le retire de la sélection, sans relancer le préremplissage', fakeAsync(() => {
    storyboard.prefill.and.returnValue(of(prefilled));
    component.form.controls.period.setValue('05/2026');
    component.form.controls.kpiIds.setValue(['k1', 'k2', 'k3']);
    tick(300);

    component.removeRow(1);
    tick(300);

    expect(component.form.controls.kpiIds.value).toEqual(['k1', 'k3']);
    expect(component.points.length).toBe(2);
    expect(storyboard.prefill).toHaveBeenCalledTimes(1);
  }));

  it('ne préremplit rien sans mois, et dit l\'échec du préremplissage', fakeAsync(() => {
    component.form.controls.kpiIds.setValue(['k1']);
    tick(300);
    expect(storyboard.prefill).not.toHaveBeenCalled();

    storyboard.prefill.and.returnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    component.form.controls.period.setValue('05/2026');
    tick(300);
    fixture.detectChanges();
    expect(component.prefillError).toContain('404');
    expect(un('prefill-error')).not.toBeNull();
    expect(component.prefilling).toBeFalse();
  }));

  it('l\'exemple prend un mois MM/AAAA de la liste', () => {
    component.loadExample();
    expect(component.form.value.period).toBe(component.months[1]);
    expect(component.form.value.period).toMatch(/^\d{2}\/\d{4}$/);
    expect(component.points.length).toBe(4);
  });

  it('envoie le mois choisi et les lignes au moteur', () => {
    component.loadExample();
    storyboard.generate.and.returnValue(of({
      narrative: 'Récit.', provider: 'ollama', period: component.months[1], sources: [], mode: 'ai'
    }));
    component.run();
    const req = storyboard.generate.calls.mostRecent().args[0];
    expect(req.period).toBe(component.months[1]);
    expect(req.points.length).toBe(4);
    expect(component.result?.narrative).toBe('Récit.');
  });

  it('refuse de partir sans période ni indicateur', () => {
    component.run();
    expect(component.error).toContain('période');
    component.form.controls.period.setValue('05/2026', { emitEvent: false });
    component.run();
    expect(component.error).toContain('indicateur');
    expect(storyboard.generate).not.toHaveBeenCalled();
  });

  it('dit clairement une génération trop longue (504) et une demande refusée (422)', () => {
    component.loadExample();
    const cas: Array<[number, string]> = [
      [504, 'trop longue'], [422, 'refusé'], [400, 'MM/AAAA'], [0, 'injoignable'], [413, 'Trop'],
      [429, 'quota'], [502, 'Passerelle'], [503, 'disjoncteur'], [500, 'HTTP 500']
    ];
    for (const [status, attendu] of cas) {
      storyboard.generate.and.returnValue(throwError(() => new HttpErrorResponse({ status })));
      component.run();
      expect(component.error).withContext(`HTTP ${status}`).toContain(attendu);
      expect(component.loading).toBeFalse();
    }
  });
});
