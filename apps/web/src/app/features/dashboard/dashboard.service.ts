import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { BehaviorSubject, Observable, forkJoin, of } from 'rxjs';
import { catchError, map, shareReplay, switchMap } from 'rxjs/operators';

import { environment } from '../../../environments/environment';
import { ForecastService } from '../forecast/forecast.service';
import { ForecastResponse } from '../forecast/forecast.types';
import {
  AiPrediction, AlignmentBar, ComplianceHeatCell, DefectByCategory,
  ExecutiveDashboardResponse, KpiCard, KpiState, QualityTrendPoint, TopRisk
} from './dashboard.types';

/** KPI prévus sur la carte : chaque prévision est un appel au modèle. */
export const PREDICTED_KPIS = 4;
/** Horizon de prévision, en périodes de mesure du KPI. */
export const PREDICTION_HORIZON = 3;
/** Le modèle refuse une série plus courte (ai-service, `_MIN_POINTS`). */
const FORECAST_MIN_POINTS = 4;

interface KpiTrendResponse { points: { value: number }[]; }

/**
 * Service du dashboard exécutif (§7.1).
 *
 * Il consomme `GET /api/v1/dashboards/executive`, qui agrège côté serveur les données
 * RÉELLES du tenant : catalogue KPI et ses mesures, non-conformités ouvertes, items
 * FMEA à RPN élevé, CAPA critiques en retard et scores d'alignement normatif.
 *
 * Historique : cette page était intégralement alimentée par des constantes codées en
 * dur (aucun appel HTTP), ce qui affichait des chiffres fictifs sur la vue de direction
 * et contredisait l'invariant §18.2 #8 — « aucun KPI affiché sans définition explicite ».
 * Les cartes proviennent désormais du catalogue KPI, donc chacune porte sa formule, sa
 * cible, ses seuils et son propriétaire.
 *
 * Un seul aller-retour alimente toutes les sections : la requête est partagée entre les
 * différents flux exposés ci-dessous, et rejouée à chaque appel de {@link refresh}.
 */
@Injectable({ providedIn: 'root' })
export class DashboardService {

  private readonly endpoint = `${environment.apiBaseUrl}/api/v1/dashboards/executive`;

  /** Déclencheur de (re)chargement — `refresh()` relance l'unique requête. */
  private readonly reload$ = new BehaviorSubject<void>(undefined);

  /**
   * Requête partagée. `refCount: false` : les sections du dashboard s'abonnent à des
   * instants légèrement différents (certaines sont derrière un `*ngIf`) ; avec
   * `refCount: true`, un abonnement tardif relancerait un appel HTTP complet.
   */
  private readonly overview$: Observable<ExecutiveDashboardResponse> = this.reload$.pipe(
    switchMap(() => this.http.get<ExecutiveDashboardResponse>(this.endpoint).pipe(
      // Dégradation propre : la page reste affichable (sections vides) si l'API
      // est indisponible, plutôt que de laisser des spinners tourner sans fin.
      catchError(() => of(EMPTY_DASHBOARD))
    )),
    shareReplay({ bufferSize: 1, refCount: false })
  );

  constructor(private readonly http: HttpClient,
              private readonly forecast: ForecastService) {}

  /** Relance l'agrégation (bouton « rafraîchir », retour sur la page). */
  refresh(): void {
    this.reload$.next();
  }

  /** Horodatage de l'agrégat servi ; `null` quand l'API n'a rien rendu. */
  getGeneratedAt(): Observable<string | null> {
    return this.overview$.pipe(map(d => d.generatedAt || null));
  }

  getExecutiveKpis(): Observable<KpiCard[]> {
    return this.overview$.pipe(map(d => d.kpis.map(toKpiCard)));
  }

  getQualityTrend(): Observable<QualityTrendPoint[]> {
    return this.overview$.pipe(map(d => d.qualityTrend.map(p => ({
      month: formatPeriod(p.periodStart),
      value: p.value ?? 0,
      target: p.targetValue ?? 0
    }))));
  }

  getDefectsByCategory(): Observable<DefectByCategory[]> {
    return this.overview$.pipe(map(d => d.defectsByCategory.map(x => ({
      category: x.category,
      count: x.count
    }))));
  }

  /**
   * Heatmap de conformité : une ligne par norme adoptée, une colonne par section de la
   * norme. Les scores viennent du moteur d'alignement du Standards Hub (§8.7).
   */
  getComplianceHeatmap(): Observable<ComplianceHeatCell[]> {
    return this.overview$.pipe(map(d => d.alignment.flatMap(bar =>
      (bar.sections ?? []).map(section => ({
        norm: bar.standardCode,
        clause: `§${section.sectionCode}`,
        score: Math.round(section.score)
      }))
    )));
  }

  getTopRisks(): Observable<TopRisk[]> {
    return this.overview$.pipe(map(d => d.topRisks.map(r => ({
      id: r.id,
      title: r.title,
      source: r.rpn != null ? `FMEA · RPN ${r.rpn}` : r.source,
      sourceType: r.source === 'CAPA' ? 'CAPA' : 'FMEA',
      severity: toSeverity(r.severity),
      due: r.dueDate ?? undefined
    }))));
  }

  /**
   * Prédictions IA (§6.5) : la prévision réelle de quelques KPI, pas un texte d'exemple.
   *
   * Pour chaque KPI retenu, sa série de mesures part au modèle de prévision déjà en
   * service (`POST /api/v1/ai/forecast/kpi`, lissage de Holt, passerelle IA et ses
   * garde-fous). La carte dit si la cible sera tenue à {@link PREDICTION_HORIZON}
   * périodes, avec la valeur prévue, son intervalle à 95 % et le nombre de mesures
   * qui l'ont produite (§22 #13 : une prédiction montre ses sources et sa confiance).
   *
   * La confiance affichée est la probabilité de ce que dit le titre : P(cible tenue)
   * si le titre l'annonce tenue, son complément sinon.
   *
   * Les KPI hors cible passent en premier : c'est sur eux que la direction attend une
   * prévision. Un KPI sans cible, sans assez de mesures, ou dont la prévision échoue
   * est simplement omis — jamais remplacé par un chiffre inventé.
   */
  getAiPredictions(): Observable<AiPrediction[]> {
    return this.overview$.pipe(
      switchMap(d => {
        const retenus = d.kpis
          .filter(k => k.targetValue !== null && k.value !== null)
          .map((k, rang) => ({ k, rang }))
          .sort((a, b) => healthRank(a.k.health) - healthRank(b.k.health) || a.rang - b.rang)
          .slice(0, PREDICTED_KPIS)
          .map(x => x.k);
        return retenus.length ? forkJoin(retenus.map(k => this.predict(k))) : of([]);
      }),
      map(list => list.filter((p): p is AiPrediction => p !== null))
    );
  }

  private predict(k: ExecutiveDashboardResponse['kpis'][number]): Observable<AiPrediction | null> {
    return this.http.get<KpiTrendResponse>(`${environment.apiBaseUrl}/api/v1/kpis/${k.kpiId}/trend`).pipe(
      map(t => t.points.map(p => Number(p.value))),
      switchMap(values => values.length < FORECAST_MIN_POINTS
        ? of(null)
        : this.forecast.forecast({
          values,
          target: k.targetValue as number,
          horizon: PREDICTION_HORIZON,
          direction: k.direction === 'LOWER_IS_BETTER' ? 'at_most' : 'at_least'
        }).pipe(map(f => toPrediction(k, f, values.length)))),
      catchError(() => of(null))
    );
  }

  getAlignmentBars(): Observable<AlignmentBar[]> {
    return this.overview$.pipe(map(d => d.alignment.map(b => ({
      standardCode: b.standardCode,
      standardName: b.standardName,
      score: Math.round(b.score),
      status: b.status
    }))));
  }

  /**
   * Drill-down niveau 2 (§7.3). Le référentiel NC ne modélise pas de sous-catégorie :
   * il n'y a donc rien de réel à afficher sous une catégorie 6M. La liste est vide tant
   * que le modèle ne porte pas cette dimension.
   */
  getDefectSubcategoriesSync(_category: string): DefectByCategory[] {
    return [];
  }
}

/** Réponse neutre utilisée quand l'API est indisponible. */
const EMPTY_DASHBOARD: ExecutiveDashboardResponse = {
  kpis: [], qualityTrend: [], defectsByCategory: [], topRisks: [], alignment: [],
  generatedAt: ''
};

/** Correspondance santé serveur → état visuel de la carte. */
function toState(health: string): KpiState {
  switch (health) {
    case 'OK': return 'good';
    case 'WARNING': return 'warn';
    case 'CRITICAL': return 'bad';
    default: return 'neutral';
  }
}

function toSeverity(severity: string): TopRisk['severity'] {
  switch (severity) {
    case 'CRITICAL': return 'critical';
    case 'HIGH': return 'high';
    default: return 'medium';
  }
}

/**
 * Icône de la carte, déduite de la catégorie du KPI. Le catalogue ne porte pas d'icône
 * (c'est une préoccupation de présentation, pas de définition d'indicateur).
 */
function iconFor(category: string | null): string {
  switch ((category ?? '').toLowerCase()) {
    case 'capa-actions': return 'engineering';
    case 'compliance': return 'workspace_premium';
    case 'audit': return 'fact_check';
    case 'supplier': return 'local_shipping';
    case 'risk': return 'warning';
    case 'cost': return 'paid';
    default: return 'monitoring';
  }
}

function toKpiCard(k: ExecutiveDashboardResponse['kpis'][number]): KpiCard {
  return {
    id: k.kpiId,
    label: k.name,
    // Une carte sans mesure reste affichée : c'est une information en soi (le KPI est
    // défini mais pas encore mesuré), et la masquer ferait mentir le catalogue.
    value: k.value ?? '—',
    unit: k.unit ?? '',
    trend: k.trendDelta ?? undefined,
    target: k.targetValue ?? undefined,
    description: k.description ?? '',
    icon: iconFor(k.category),
    state: toState(k.health),
    trendInvertedIsGood: k.direction === 'LOWER_IS_BETTER'
  };
}

/** Libellé d'axe : `2026-05` — court, trié naturellement, indépendant de la locale. */
function formatPeriod(iso: string | null): string {
  if (!iso) return '';
  return iso.slice(0, 7);
}

/** Ordre de passage sur la carte des prédictions : le plus mal en point d'abord. */
function healthRank(health: string): number {
  switch (health) {
    case 'CRITICAL': return 0;
    case 'WARNING': return 1;
    case 'OK': return 2;
    default: return 3;
  }
}

/** Arrondi d'affichage : deux décimales au plus, sans zéros inutiles. */
function round2(x: number): number {
  return Math.round(x * 100) / 100;
}

function toPrediction(k: ExecutiveDashboardResponse['kpis'][number], f: ForecastResponse,
                      count: number): AiPrediction {
  const tenue = f.probability >= 0.5;
  const fin = f.points[f.points.length - 1];
  const unit = k.unit ?? '';
  const name = k.name;
  return {
    id: k.kpiId,
    kind: 'objective',
    title: tenue
      ? $localize`:@@dashboard.pred.target-held:${name}:name: — cible tenue`
      : $localize`:@@dashboard.pred.target-missed:${name}:name: — cible manquée`,
    detail: $localize`:@@dashboard.pred.detail:Prévu ${round2(fin.value)}:value: ${unit}:unit: (de ${round2(fin.low)}:low: à ${round2(fin.high)}:high:), cible ${round2(f.target)}:target: ${unit}:unit2: — lissage de Holt sur ${count}:count: mesures.`,
    confidence: tenue ? f.probability : 1 - f.probability,
    horizon: $localize`:@@dashboard.pred.horizon:${f.horizon}:count: périodes`,
    state: f.probability >= 0.7 ? 'good' : f.probability >= 0.4 ? 'warn' : 'bad'
  };
}
