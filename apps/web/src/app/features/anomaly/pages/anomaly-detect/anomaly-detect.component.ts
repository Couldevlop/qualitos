import { HttpErrorResponse } from '@angular/common/http';
import { formatDate, formatNumber } from '@angular/common';
import { Component, Inject, LOCALE_ID, OnInit } from '@angular/core';
import { FormBuilder, FormControl, Validators } from '@angular/forms';
import type { EChartsCoreOption } from 'echarts/core';
import { forkJoin, of } from 'rxjs';
import { catchError, finalize } from 'rxjs/operators';

import { alignMatrix } from '../../../../shared/ai-sources/series';
import { AnomalyReading, readAnomalies } from './anomaly-reading';
import { KpisService } from '../../../kpis/kpis.service';
import { KpiResponse } from '../../../kpis/kpis.types';

import { AnomalyService } from '../../anomaly.service';
import {
  AnomalyDetectResponse,
  AnomalyExplainResponse,
  AnomalyMethod,
  AnomalyPoint
} from '../../anomaly.types';

/**
 * Détection d'anomalies non-supervisée multivariée (§3.4, §12.1) : l'utilisateur
 * part des indicateurs du catalogue (une ligne par période commune, une colonne par
 * indicateur) ou saisit une matrice (variables séparées par virgule/espace)
 * et choisit la méthode (Isolation Forest ou reconstruction par ACP) ; l'IA calcule un
 * score d'anomalie par échantillon et marque les plus anormaux (quantile de contamination
 * ou seuil explicite). Le graphe met en évidence les échantillons hors-norme.
 */
@Component({
  selector: 'qos-anomaly-detect',
  templateUrl: './anomaly-detect.component.html',
  styleUrls: ['./anomaly-detect.component.scss'],
  standalone: false
})
export class AnomalyDetectComponent implements OnInit {

  readonly form = this.fb.group({
    matrixText: ['', [Validators.required]],
    method: ['isolation_forest' as AnomalyMethod, [Validators.required]],
    contamination: [0.1, [Validators.min(0.0001), Validators.max(0.5)]],
    threshold: [null as number | null],
    // Ce que décrit la matrice. Sans lui, la détection reste un constat sans
    // objet : on ne saurait pas sur quoi ouvrir une action corrective.
    subject: ['', [Validators.maxLength(120)]],
    openCapa: [false]
  });

  /**
   * Matrice de démonstration : nuage 2D régulier (~y=2x) + un point franchement
   * aberrant en dernière ligne, que les deux méthodes isolent.
   */
  readonly example = [
    '1.0, 2.0',
    '2.0, 4.1',
    '3.0, 5.9',
    '4.0, 8.0',
    '5.0, 10.1',
    '6.0, 11.9',
    '7.0, 14.0',
    '8.0, 16.1',
    '9.0, 17.9',
    '12.0, -8.0'
  ].join('\n');

  loading = false;
  result: AnomalyDetectResponse | null = null;
  error: string | null = null;
  chartOption: EChartsCoreOption | null = null;

  /** Matrice saisie (conservée pour expliquer un échantillon précis). */
  private matrix: number[][] = [];
  /** Explication SHAP en cours / affichée. */
  explanation: AnomalyExplainResponse | null = null;
  explainChartOption: EChartsCoreOption | null = null;
  explainingIndex: number | null = null;

  /** Indicateurs actifs, proposés comme variables de la matrice. */
  kpis: KpiResponse[] = [];
  /** Vrai tant que le catalogue n'a pas répondu : la liste vide n'est pas encore une réponse. */
  kpisLoading = true;
  readonly kpiSelection = new FormControl<string[]>([], { nonNullable: true });
  sourceLoading = false;
  sourceInfo: string | null = null;
  /** Nom de chaque colonne quand la matrice vient du catalogue ; vide en saisie libre. */
  columnNames: string[] = [];
  /** Période de chaque ligne quand la matrice vient des indicateurs. */
  private periods: string[] = [];
  /** Lecture en clair du dernier résultat. */
  reading: AnomalyReading | null = null;

  constructor(
    private readonly fb: FormBuilder,
    private readonly anomaly: AnomalyService,
    private readonly kpiService: KpisService,
    @Inject(LOCALE_ID) private readonly locale: string
  ) {}

  ngOnInit(): void {
    // Le catalogue est une aide : s'il ne répond pas, la saisie libre reste.
    this.kpiService.list(0, 100, 'ACTIVE').pipe(catchError(() => of(null)), finalize(() => (this.kpisLoading = false)))
      .subscribe(page => (this.kpis = page?.content ?? []));
  }

  /**
   * Construit la matrice à partir des indicateurs choisis : une ligne par
   * période mesurée pour TOUS, une colonne par indicateur.
   */
  loadFromKpis(): void {
    const chosen = this.kpis.filter(k => this.kpiSelection.value.includes(k.id));
    if (chosen.length < 2) {
      this.error = $localize`:@@anomaly.detect.source-pick-two:Choisissez au moins deux indicateurs : l'analyse est multivariée.`;
      return;
    }
    this.error = null;
    this.sourceInfo = null;
    this.sourceLoading = true;
    forkJoin(chosen.map(k => this.kpiService.listMeasurements(k.id, 0, 200)))
      .pipe(finalize(() => (this.sourceLoading = false)))
      .subscribe({
        next: pages => {
          const aligned = alignMatrix(pages.map(p => p.content));
          this.columnNames = chosen.map(k => k.code);
          this.periods = aligned.periods;
          this.form.patchValue({
            matrixText: aligned.rows.map(row => row.join(', ')).join('\n'),
            subject: this.form.value.subject?.trim()
              ? this.form.value.subject
              : chosen.map(k => k.name).join(' / ').slice(0, 120)
          });
          const rows = aligned.rows.length;
          const count = chosen.length;
          this.sourceInfo = rows === 0
            ? $localize`:@@anomaly.detect.source-no-common:Ces indicateurs n'ont aucune période mesurée en commun.`
            : $localize`:@@anomaly.detect.source-loaded:${rows}:rows: période(s) communes à ${count}:count: indicateurs.`;
        },
        error: () => {
          this.error = $localize`:@@anomaly.detect.source-error:Impossible de charger les mesures des indicateurs choisis.`;
        }
      });
  }

  /** Nom d'une variable : le code de l'indicateur, sinon son rang. */
  variableLabel(index: number): string {
    return this.columnNames[index]
      ?? $localize`:@@anomaly.detect.variable-prefix:Variable` + ` ${index + 1}`;
  }

  variablesPerSample(count: number): string {
    return $localize`:@@anomaly.detect.variables-per-sample:${count}:count: variable(s) par échantillon`;
  }

  /** Une saisie à la main ne porte plus les noms des indicateurs. */
  onManualEdit(): void {
    this.columnNames = [];
    this.periods = [];
    this.sourceInfo = null;
  }

  loadExample(): void {
    this.columnNames = [];
    this.periods = [];
    this.sourceInfo = null;
    this.form.patchValue({
      matrixText: this.example,
      method: 'isolation_forest',
      contamination: 0.1,
      threshold: null
    });
  }

  /** Découpe le texte libre en matrice : une ligne = un échantillon, séparateurs , ; espace. */
  private parseMatrix(): number[][] {
    const raw = this.form.value.matrixText ?? '';
    return raw
      .split(/\r?\n/)
      .map(line => line.trim())
      .filter(line => line.length > 0)
      .map(line => line
        .split(/[\s,;]+/)
        .map(t => t.trim())
        .filter(t => t.length > 0)
        .map(Number));
  }

  detect(): void {
    if (this.loading) {
      return;
    }
    const matrix = this.parseMatrix();
    if (matrix.length === 0) {
      this.error = $localize`:@@anomaly.detect.err-no-data:Saisissez au moins un échantillon (une ligne de nombres).`;
      return;
    }
    const width = matrix[0].length;
    if (width === 0 || matrix.some(row => row.length !== width)) {
      this.error = $localize`:@@anomaly.detect.err-ragged:Toutes les lignes doivent avoir le même nombre de variables (≥ 1).`;
      return;
    }
    if (matrix.some(row => row.some(v => !Number.isFinite(v)))) {
      this.error = $localize`:@@anomaly.detect.err-numbers:La matrice ne doit contenir que des nombres.`;
      return;
    }
    const contamination = this.form.value.contamination ?? 0.1;
    if (!(contamination > 0 && contamination <= 0.5)) {
      this.error = $localize`:@@anomaly.detect.err-contamination:La contamination doit être dans l'intervalle ]0 ; 0,5].`;
      return;
    }
    const threshold = this.form.value.threshold;
    if (this.form.value.openCapa === true && !(this.form.value.subject ?? '').trim()) {
      // Le serveur refuserait d'ouvrir un dossier sans sujet, en silence. Le
      // dire ici évite à l'utilisateur de croire qu'une CAPA a été créée.
      this.error = $localize`:@@anomaly.detect.err-subject:Indiquez ce que décrit la matrice pour pouvoir ouvrir une CAPA.`;
      return;
    }
    if (this.form.value.openCapa === true && threshold == null) {
      // La CAPA ne s'ouvre que sur les points qui dépassent un seuil choisi :
      // le quantile de contamination marque toujours une part des points comme
      // anormaux, même sur des données saines.
      this.error = $localize`:@@anomaly.detect.err-threshold:Indiquez un seuil explicite pour ouvrir une CAPA : elle ne s'ouvre que sur les points qui l'atteignent.`;
      return;
    }

    this.matrix = matrix;
    this.loading = true;
    this.error = null;
    this.result = null;
    this.reading = null;
    this.chartOption = null;
    this.explanation = null;
    this.explainChartOption = null;
    this.explainingIndex = null;

    const subject = (this.form.value.subject ?? '').trim();
    const openCapa = this.form.value.openCapa === true;

    this.anomaly.detect({
      samples: matrix,
      method: this.form.value.method ?? 'isolation_forest',
      contamination,
      threshold: threshold ?? undefined,
      subject: subject || undefined,
      openCapa: openCapa || undefined
    }).subscribe({
      next: res => {
        this.result = res;
        this.reading = readAnomalies(res, {
          matrix,
          variableLabel: i => this.variableLabel(i),
          periods: this.periods,
          format: v => formatNumber(v, this.locale, '1.0-3'),
          formatPeriod: p => formatDate(p.slice(0, 10), 'longDate', this.locale)
        });
        this.chartOption = this.buildChart(res);
        this.loading = false;
      },
      error: (err: HttpErrorResponse) => {
        this.loading = false;
        this.error = this.messageFor(err);
      }
    });
  }

  /** Échantillons marqués anormaux (pour la table), triés par score décroissant. */
  anomalies(res: AnomalyDetectResponse): AnomalyPoint[] {
    return (res.points ?? []).filter(p => p.isAnomaly).sort((a, b) => b.score - a.score);
  }

  methodLabel(method: AnomalyMethod): string {
    return method === 'reconstruction'
      ? $localize`:@@anomaly.detect.method-reconstruction:Reconstruction (ACP)`
      : $localize`:@@anomaly.detect.method-iforest:Isolation Forest`;
  }

  /** Libellé de la variable dominante (mode reconstruction) ; tiret si absent. */
  topFeatureLabel(p: AnomalyPoint): string {
    return p.topFeature == null ? '—' : this.variableLabel(p.topFeature);
  }

  /** Demande l'explication SHAP du score d'anomalie de l'échantillon `index`. */
  explain(index: number): void {
    if (this.explainingIndex === index && this.explanation) {
      return;
    }
    this.explainingIndex = index;
    this.explanation = null;
    this.explainChartOption = null;
    this.anomaly.explain({ samples: this.matrix, index }).subscribe({
      next: res => {
        this.explanation = res;
        this.explainChartOption = this.buildExplainChart(res);
      },
      error: (err: HttpErrorResponse) => {
        this.explainingIndex = null;
        this.error = this.messageFor(err);
      }
    });
  }

  private buildExplainChart(res: AnomalyExplainResponse): EChartsCoreOption {
    const pushColor = cssToken('--qos-danger-fg', '#b91c1c');   // pousse vers l'anormalité (contribution > 0)
    const pullColor = cssToken('--qos-chart-1', '#1d4ed8');   // pousse vers la normalité (contribution < 0)
    // Trié par contribution croissante pour un affichage barres horizontales lisible.
    const sorted = [...(res.contributions ?? [])].sort((a, b) => a.contribution - b.contribution);
    return {
      tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
      grid: { left: 90, right: 24, top: 16, bottom: 28 },
      xAxis: { type: 'value', name: 'Contribution' },
      yAxis: {
        type: 'category',
        data: sorted.map(c => this.variableLabel(c.feature))
      },
      series: [{
        type: 'bar',
        data: sorted.map(c => ({
          value: c.contribution,
          itemStyle: { color: c.contribution >= 0 ? pushColor : pullColor }
        })),
        barMaxWidth: 22
      }]
    };
  }

  private buildChart(res: AnomalyDetectResponse): EChartsCoreOption {
    const normalColor = '#2563EB';
    const anomalyColor = '#DC2626';
    const points = res.points ?? [];
    const data = points.map(p => ({
      value: p.score,
      itemStyle: { color: p.isAnomaly ? anomalyColor : normalColor }
    }));
    const categories = points.map(p => `${p.index + 1}`);
    return {
      tooltip: { trigger: 'axis' },
      grid: { left: 48, right: 24, top: 28, bottom: 40 },
      xAxis: {
        type: 'category',
        data: categories,
        name: $localize`:@@anomaly.detect.axis-sample:Échantillon`,
        nameLocation: 'middle',
        nameGap: 26
      },
      yAxis: {
        type: 'value',
        name: $localize`:@@anomaly.detect.axis-score:Score`,
        scale: true
      },
      series: [
        {
          type: 'bar',
          data,
          barMaxWidth: 26,
          // markLine du seuil seulement si présent (contrat complet).
          ...(res.threshold != null ? { markLine: {
            symbol: 'none' as const,
            data: [
              {
                yAxis: res.threshold,
                lineStyle: { color: anomalyColor, type: 'dashed' as const },
                label: {
                  formatter: $localize`:@@anomaly.detect.threshold-mark:Seuil` + ` ${res.threshold.toFixed(3)}`,
                  color: anomalyColor,
                  position: 'end' as const
                }
              }
            ]
          } } : {})
        }
      ]
    };
  }

  private messageFor(err: HttpErrorResponse): string {
    switch (err.status) {
      case 0: return $localize`:@@anomaly.detect.err-backend:Backend injoignable (engine sur 8082 ?).`;
      case 400: return $localize`:@@anomaly.detect.err-invalid:Matrice invalide (1 à 50000 échantillons, contamination ∈ ]0 ; 0,5]).`;
      case 413: return $localize`:@@anomaly.detect.err-too-large:Matrice trop volumineuse (garde-fou IA).`;
      case 429: return $localize`:@@anomaly.detect.err-quota:Débit/quota IA dépassé pour ce tenant — réessayez plus tard.`;
      case 502: return $localize`:@@anomaly.detect.err-gateway:Passerelle IA indisponible (ai-service injoignable).`;
      case 503: return $localize`:@@anomaly.detect.err-unavailable:Service IA momentanément indisponible (disjoncteur ouvert).`;
      default:  return $localize`:@@anomaly.detect.err-generic:Échec de la détection (HTTP ${err.status}:status:).`;
    }
  }
}

/** Valeur d'un jeton du thème courant, ou le repli si le document n'en a pas. */
function cssToken(name: string, fallback: string): string {
  if (typeof document === 'undefined') {
    return fallback;
  }
  const value = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  return value || fallback;
}
