import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { AbstractControl, FormArray, FormBuilder, FormGroup, Validators } from '@angular/forms';
import { EMPTY, Observable, Subscription, merge, of } from 'rxjs';
import { catchError, debounceTime, expand, map, reduce, switchMap } from 'rxjs/operators';

import { KpisService } from '../../../kpis/kpis.service';
import { KpiResponse } from '../../../kpis/kpis.types';
import { StoryboardService } from '../../storyboard.service';
import { IndicatorPoint, StoryboardPrefillPoint, StoryboardResponse } from '../../storyboard.types';

/** Taille de page de la liste des KPI : le plafond accepté par le serveur. */
const KPI_PAGE_SIZE = 100;

/** Mois proposés : le mois en cours et les 23 précédents. */
const MONTHS_OFFERED = 24;

/** Les mois proposés, du plus récent au plus ancien, au format « MM/AAAA ». */
export function recentMonths(today: Date, count = MONTHS_OFFERED): string[] {
  const months: string[] = [];
  for (let i = 0; i < count; i++) {
    const d = new Date(today.getFullYear(), today.getMonth() - i, 1);
    months.push(`${`${d.getMonth() + 1}`.padStart(2, '0')}/${d.getFullYear()}`);
  }
  return months;
}

/**
 * Storyboard IA (§7.4) : l'utilisateur choisit le mois de la revue et les KPI à commenter ;
 * le moteur préremplit une ligne par KPI avec la mesure du mois (libellé, unité, cible, valeur,
 * tendance). Les lignes restent modifiables et la saisie manuelle reste possible. L'IA rédige
 * ensuite un COURT récit narratif factuel pour une revue de direction. Le récit, le rappel des
 * chiffres source (explicabilité §12.3) et un disclaimer « récit généré par IA, à valider »
 * sont affichés.
 *
 * L'IA suggère, l'humain décide : le texte est explicitement présenté comme à valider.
 */
@Component({
  selector: 'qos-storyboard',
  templateUrl: './storyboard.component.html',
  styleUrls: ['./storyboard.component.scss'],
  standalone: false
})
export class StoryboardComponent implements OnInit, OnDestroy {

  readonly months = recentMonths(new Date());

  readonly form = this.fb.group({
    period: ['', [Validators.required]],
    context: [''],
    kpiIds: [[] as string[]],
    points: this.fb.array([this.newPoint()])
  });

  /** KPI actifs du client, proposés dans la liste à choix multiple. */
  kpis: KpiResponse[] = [];
  kpisLoading = true;
  kpisError = false;

  prefilling = false;
  prefillError: string | null = null;

  loading = false;
  result: StoryboardResponse | null = null;
  error: string | null = null;

  private readonly subs = new Subscription();

  constructor(
    private readonly fb: FormBuilder,
    private readonly storyboard: StoryboardService,
    private readonly kpisService: KpisService
  ) {}

  ngOnInit(): void {
    this.subs.add(this.activeKpis().subscribe({
      next: list => {
        this.kpis = list;
        this.kpisLoading = false;
      },
      error: () => {
        this.kpisLoading = false;
        this.kpisError = true;
      }
    }));

    // Le choix du mois ou des KPI relance le préremplissage, sur les valeurs du moment ;
    // la dernière demande gagne.
    const period = this.form.controls.period;
    const kpiIds = this.form.controls.kpiIds;
    this.subs.add(merge(period.valueChanges, kpiIds.valueChanges).pipe(
      debounceTime(300),
      switchMap(() => this.prefill(period.value ?? '', kpiIds.value ?? []))
    ).subscribe());
  }

  ngOnDestroy(): void {
    this.subs.unsubscribe();
  }

  get points(): FormArray {
    return this.form.get('points') as FormArray;
  }

  pointGroup(i: number): FormGroup {
    return this.points.at(i) as FormGroup;
  }

  /** Toutes les pages de KPI actifs : le serveur plafonne une page à 100. */
  private activeKpis(): Observable<KpiResponse[]> {
    return this.kpisService.list(0, KPI_PAGE_SIZE, 'ACTIVE').pipe(
      expand(page => page.number + 1 < page.totalPages
        ? this.kpisService.list(page.number + 1, KPI_PAGE_SIZE, 'ACTIVE')
        : EMPTY),
      reduce((all, page) => all.concat(page.content), [] as KpiResponse[])
    );
  }

  private newPoint(seed?: Partial<IndicatorPoint>, prefill?: StoryboardPrefillPoint, period?: string): FormGroup {
    return this.fb.group({
      kpiId: [prefill?.kpiId ?? null],
      prefillPeriod: [period ?? null],
      availability: [prefill?.availability ?? null],
      readings: [prefill?.readings ?? 0],
      label: [seed?.label ?? '', [Validators.required]],
      value: [seed?.value ?? '', [Validators.required]],
      unit: [seed?.unit ?? ''],
      trend: [seed?.trend ?? ''],
      target: [seed?.target ?? '']
    });
  }

  /**
   * Remplace les lignes issues des KPI par celles du mois choisi. Les lignes saisies à la main
   * restent ; une ligne vide est retirée. Rien ne part sans mois ni KPI.
   */
  private prefill(period: string, kpiIds: string[]): Observable<void> {
    this.prefillError = null;
    if (!period || kpiIds.length === 0) {
      this.replaceKpiRows([]);
      return of(undefined);
    }
    this.prefilling = true;
    return this.storyboard.prefill({ period, kpiIds }).pipe(
      map(res => {
        this.prefilling = false;
        this.replaceKpiRows(res.points, res.period);
      }),
      catchError((err: HttpErrorResponse) => {
        this.prefilling = false;
        this.prefillError = $localize`:@@storyboard.err-prefill:Préremplissage impossible (HTTP ${err.status}:status:). Les lignes restent modifiables à la main.`;
        return of(undefined);
      })
    );
  }

  /**
   * Une ligne de KPI déjà préremplie pour ce même mois est gardée telle quelle : ajouter un KPI
   * à la sélection ne doit pas effacer ce que l'utilisateur a corrigé sur les autres. Changer de
   * mois, en revanche, remplace toutes les lignes de KPI : leurs valeurs ne valent plus.
   */
  private replaceKpiRows(points: StoryboardPrefillPoint[], period?: string): void {
    const manual = this.points.controls.filter(c => {
      const v = c.value;
      return !v.kpiId && ((v.label ?? '').trim() || (v.value ?? '').trim());
    });
    const kept = new Map(this.points.controls
      .filter(c => c.value.kpiId && c.value.prefillPeriod === period)
      .map(c => [c.value.kpiId as string, c]));
    this.points.clear();
    points.forEach(p => this.points.push(kept.get(p.kpiId) ?? this.newPoint({
      label: p.label,
      value: p.value ?? '',
      unit: p.unit ?? '',
      trend: p.trend ?? '',
      target: p.target ?? ''
    }, p, period)));
    manual.forEach(c => this.points.push(c));
    if (this.points.length === 0) {
      this.points.push(this.newPoint());
    }
  }

  /** La ligne vient d'un KPI qui n'a aucun relevé ce mois-là, et sa valeur n'est pas encore saisie. */
  isUnmeasured(i: number): boolean {
    return StoryboardComponent.awaitsValue(this.pointGroup(i));
  }

  private static awaitsValue(c: AbstractControl): boolean {
    return c.value.availability === 'NO_MEASUREMENT' && !(c.value.value ?? '').trim();
  }

  /** Nombre de relevés moyennés pour la ligne (plus d'un : la valeur est leur moyenne). */
  readingsOf(i: number): number {
    return this.pointGroup(i).value.readings ?? 0;
  }

  get unmeasuredCount(): number {
    return this.points.controls.filter(c => StoryboardComponent.awaitsValue(c)).length;
  }

  addRow(): void {
    this.points.push(this.newPoint());
  }

  removeRow(i: number): void {
    if (this.points.length <= 1) {
      return;
    }
    const kpiId = this.pointGroup(i).value.kpiId as string | null;
    this.points.removeAt(i);
    if (kpiId) {
      // La liste à choix multiple suit les lignes : retirer la ligne retire le KPI.
      const ids = (this.form.controls.kpiIds.value ?? []).filter(id => id !== kpiId);
      this.form.controls.kpiIds.setValue(ids, { emitEvent: false });
    }
  }

  loadExample(): void {
    this.form.controls.kpiIds.setValue([], { emitEvent: false });
    this.points.clear();
    [
      { label: 'Taux de NC', value: '1,8', unit: '%', trend: '-12 %', target: '< 2' },
      { label: 'Délai moyen de clôture CAPA', value: '26', unit: 'j', trend: 'stable', target: '< 30' },
      { label: 'First Pass Yield', value: '97,4', unit: '%', trend: '+1,2 pt', target: '> 98' },
      { label: 'Audits réalisés vs planifiés', value: '8/10', trend: '2 retards', target: '10/10' }
    ].forEach(p => this.points.push(this.newPoint(p)));
    // Le mois précédent : un mois clos, celui d'une revue mensuelle.
    this.form.patchValue({ period: this.months[1], context: 'Site de Lyon, atelier mécanique' }, { emitEvent: false });
  }

  /** Indicateurs saisis, nettoyés : on ne transmet que ceux ayant un libellé ET une valeur. */
  private collectPoints(): IndicatorPoint[] {
    return this.points.controls
      .map(c => c.value as IndicatorPoint)
      .map(p => ({
        label: (p.label ?? '').trim(),
        value: (p.value ?? '').trim(),
        unit: (p.unit ?? '').trim() || undefined,
        trend: (p.trend ?? '').trim() || undefined,
        target: (p.target ?? '').trim() || undefined
      }))
      .filter(p => p.label.length > 0 && p.value.length > 0);
  }

  run(): void {
    if (this.loading) {
      return;
    }
    const period = (this.form.value.period ?? '').trim();
    if (!period) {
      this.error = $localize`:@@storyboard.err-period:Indiquez une période.`;
      return;
    }
    const points = this.collectPoints();
    if (points.length === 0) {
      this.error = $localize`:@@storyboard.err-points:Saisissez au moins un indicateur (libellé + valeur).`;
      return;
    }
    const context = (this.form.value.context ?? '').trim() || undefined;

    this.loading = true;
    this.error = null;
    this.result = null;

    this.storyboard.generate({ period, context, points }).subscribe({
      next: res => {
        this.result = res;
        this.loading = false;
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.error = this.messageFor(err);
      }
    });
  }

  private messageFor(err: HttpErrorResponse): string {
    switch (err.status) {
      case 0: return $localize`:@@storyboard.err-backend:Backend injoignable (engine sur 8082 ?).`;
      case 400: return $localize`:@@storyboard.err-invalid:Requête invalide (période au format MM/AAAA + au moins un indicateur libellé/valeur).`;
      case 413: return $localize`:@@storyboard.err-too-large:Trop d'indicateurs (garde-fou IA).`;
      case 422: return $localize`:@@storyboard.err-rejected:La passerelle IA a refusé la demande (texte trop long ou contenu refusé). Raccourcissez le contexte ou les libellés, puis relancez.`;
      case 429: return $localize`:@@storyboard.err-quota:Débit/quota IA dépassé pour ce tenant — réessayez plus tard.`;
      case 502: return $localize`:@@storyboard.err-gateway:Passerelle IA indisponible (ai-service injoignable).`;
      case 503: return $localize`:@@storyboard.err-unavailable:Service IA momentanément indisponible (disjoncteur ouvert).`;
      case 504: return $localize`:@@storyboard.err-timeout:Génération trop longue : le modèle n'a pas répondu à temps. Réessayez, ou réduisez le nombre d'indicateurs.`;
      default:  return $localize`:@@storyboard.err-generic:Échec de la génération (HTTP ${err.status}:status:).`;
    }
  }
}
