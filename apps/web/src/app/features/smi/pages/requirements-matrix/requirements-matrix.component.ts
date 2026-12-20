import { Component, OnDestroy, OnInit } from '@angular/core';
import { Subscription } from 'rxjs';

import { safeErrorMessage } from '../../../../core/http/error-message';
import { PageBreadcrumb } from '../../../../shared/ui/page-header/page-header.component';
import { StandardsService } from '../../../standards/standards.service';
import { StandardsSuggestionsService } from '../../../standards-suggestions/standards-suggestions.service';
import { AdoptionCompliance } from '../../../standards-suggestions/standards-suggestions.types';
import { ClauseAlignment } from '../../../standards/standards.types';
import { chapterLabel, coverageLabel, moduleLabel, standardShortName } from '../../smi.labels';
import { SmiStandardsOpener } from '../../smi-standards-opener.service';
import { SmiService } from '../../smi.service';
import { ChapterRow, CoverageStatus, MatrixCell, RequirementsMatrix, StandardRef } from '../../smi.types';

/** La case ouverte dans le panneau de détail. */
export interface SelectedCell {
  row: ChapterRow;
  cell: MatrixCell;
  standard: StandardRef;
}

/**
 * La matrice des exigences : chapitres communs × normes adoptées (§8.9).
 *
 * <p>Les chapitres communs de la structure-cadre (4 à 10) en lignes, chaque
 * norme adoptée en colonne, et le module de QualitOS où se fabriquent les
 * preuves. Une case dit si le chapitre est couvert, partiel ou en écart pour
 * la norme, d'après les preuves rattachées à CETTE norme — une preuve ne vaut
 * pas encore pour les autres normes qui partagent le chapitre (ADR 0090) ; la choisir ouvre le détail — les clauses encore à prouver, lues
 * dans l'alignement de la norme — et deux suites : compléter les preuves dans
 * le Standards Hub, ou ouvrir une action CAPA.
 *
 * <p>L'administrateur du client y ajoute une norme (ISO 14001 à côté d'ISO
 * 9001) : la matrice se recharge avec sa colonne.
 */
@Component({
  selector: 'qos-smi-requirements-matrix',
  templateUrl: './requirements-matrix.component.html',
  styleUrls: ['./requirements-matrix.component.scss'],
  standalone: false
})
export class RequirementsMatrixComponent implements OnInit, OnDestroy {

  matrix: RequirementsMatrix | null = null;
  loading = false;
  error: string | null = null;

  selected: SelectedCell | null = null;
  /** Les clauses du chapitre choisi qui ne sont pas entièrement prouvées. */
  gaps: ClauseAlignment[] = [];
  gapsLoading = false;
  gapsFailed = false;

  /** L'administrateur du client paramètre les normes du SMI ; les autres le consultent. */
  readonly canAddStandard: boolean;

  /**
   * Prouvé et suggéré en attente, par norme adoptée (ADR 0165). Lu à part de la
   * matrice : les cases ne comptent que le prouvé, une suggestion en attente n'y
   * entre jamais. Illisible, l'en-tête ne montre que le nom de la norme.
   */
  compliance = new Map<string, AdoptionCompliance>();

  private gapsSub?: Subscription;
  private complianceSub?: Subscription;

  constructor(
    private readonly service: SmiService,
    private readonly standards: StandardsService,
    private readonly opener: SmiStandardsOpener,
    private readonly suggestions: StandardsSuggestionsService
  ) {
    this.canAddStandard = opener.canAdd();
  }

  ngOnInit(): void {
    this.charger();
  }

  ngOnDestroy(): void {
    this.gapsSub?.unsubscribe();
    this.complianceSub?.unsubscribe();
  }

  charger(): void {
    this.loading = true;
    this.error = null;
    this.service.requirementsMatrix().subscribe({
      next: m => {
        this.matrix = m;
        this.loading = false;
        // Une norme ajoutée décale les colonnes : la case choisie se recalcule sur la nouvelle matrice.
        this.selected = null;
        this.gaps = [];
        this.selectFirstGap();
        this.chargerConformite();
      },
      error: err => {
        this.loading = false;
        this.error = safeErrorMessage(err,
          $localize`:@@smi.req.failed:La matrice des exigences n'a pas pu être chargée.`);
      }
    });
  }

  private chargerConformite(): void {
    this.complianceSub?.unsubscribe();
    this.complianceSub = this.suggestions.compliance().subscribe({
      next: list => this.compliance = new Map(list.map(c => [c.adoptionId, c])),
      error: () => this.compliance = new Map()
    });
  }

  /** La conformité d'une colonne, si elle a été lue. */
  complianceOf(s: StandardRef): AdoptionCompliance | undefined {
    return this.compliance.get(s.adoptionId);
  }

  /** Ajoute une norme ; la matrice se recharge avec sa colonne. */
  addStandard(): void {
    this.opener.open().subscribe(ref => {
      if (ref) this.charger();
    });
  }

  /** « ISO 14001:2015 » : deux titres complets côte à côte ne tiennent pas en tête de colonne. */
  shortName(s: StandardRef): string {
    return standardShortName(s.name, s.code);
  }

  /** À l'ouverture, le détail montre le premier écart (sinon le premier partiel) : c'est là qu'il faut agir. */
  private selectFirstGap(): void {
    const m = this.matrix;
    if (!m) return;
    for (const statut of ['GAP', 'PARTIAL'] as CoverageStatus[]) {
      for (const row of m.rows) {
        const i = row.cells.findIndex(c => c.status === statut);
        if (i >= 0) {
          this.select(row, row.cells[i], i);
          return;
        }
      }
    }
  }

  select(row: ChapterRow, cell: MatrixCell, index: number): void {
    const standard = this.matrix?.standards[index];
    if (!standard || cell.status === 'NOT_APPLICABLE') return;
    this.selected = { row, cell, standard };
    this.gaps = [];
    this.gapsFailed = false;
    if (cell.status === 'COVERED') return;
    this.gapsLoading = true;
    this.gapsSub?.unsubscribe();
    this.gapsSub = this.standards.getAlignment(standard.adoptionId).subscribe({
      next: a => {
        const section = a.sections.find(s => s.sectionCode === row.chapter);
        this.gaps = (section?.clauses ?? []).filter(c => c.coveredRequirements < c.totalRequirements);
        this.gapsLoading = false;
      },
      error: () => {
        this.gapsLoading = false;
        this.gapsFailed = true;
      }
    });
  }

  isSelected(row: ChapterRow, index: number): boolean {
    return !!this.selected && this.selected.row.chapter === row.chapter
      && this.selected.standard.code === this.matrix?.standards[index]?.code;
  }

  /** « Créer une action CAPA » ouvre la création CAPA préremplie ; rien n'est créé sans validation. */
  get capaQuery(): Record<string, string> {
    const s = this.selected;
    if (!s) return {};
    const chapitre = chapterLabel(s.row.chapter);
    return {
      nouveau: '1',
      titre: $localize`:@@smi.req.capa-title:${coverageLabel(s.cell.status)}:status: ${this.shortName(s.standard)}:standard: · ${s.row.chapter}:chapter: ${chapitre}:title:`,
      ref: `${s.standard.code} §${s.row.chapter}`,
      description: $localize`:@@smi.req.capa-description:${s.cell.covered}:covered: exigence(s) prouvée(s) sur ${s.cell.total}:total: au chapitre ${s.row.chapter}:chapter: de ${this.shortName(s.standard)}:standard:.`
    };
  }

  /** « 4 · Contexte de l'organisme » */
  chapterText(code: string): string {
    return `${code} · ${chapterLabel(code)}`;
  }

  modulesText(codes: string[]): string {
    return codes.map(moduleLabel).join(' · ');
  }

  coverageText = coverageLabel;

  cellLabel(row: ChapterRow, cell: MatrixCell, index: number): string {
    const norme = this.matrix?.standards[index]?.name ?? cell.standardCode;
    return $localize`:@@smi.req.cell-label:${norme}:standard:, chapitre ${row.chapter}:chapter: : ${coverageLabel(cell.status)}:status:, ${cell.covered}:covered: sur ${cell.total}:total:`;
  }

  get breadcrumbs(): PageBreadcrumb[] {
    return [
      { label: $localize`:@@smi.crumb:Tableau de bord SMI`, route: '/smi' },
      { label: $localize`:@@smi.req.crumb:Matrice des exigences` }
    ];
  }

  trackByChapter(_i: number, r: ChapterRow): string {
    return r.chapter;
  }

  trackByCode(_i: number, s: { code?: string; standardCode?: string }): string {
    return s.code ?? s.standardCode ?? '';
  }

  trackByClause(_i: number, c: ClauseAlignment): string {
    return c.clauseId;
  }
}
