import { Component, OnDestroy, OnInit } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Observable, Subscription, forkJoin, timer } from 'rxjs';
import { finalize } from 'rxjs/operators';

import { AuthService } from '../../../../core/auth/auth.service';
import { DirectoryUser } from '../../../../core/directory/directory.types';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { DocumentsService } from '../../../documents/documents.service';
import { DocumentResponse } from '../../../documents/documents.types';
import { StandardsExtrasService } from '../../../standards-extras/standards-extras.service';
import { DECIDE_ROLES } from '../../../standards-suggestions/components/suggestion-card/suggestion-card.component';
import { clauseLabel, verdictLabel } from '../../../standards-suggestions/standards-suggestions.labels';
import { StandardsSuggestionsService } from '../../../standards-suggestions/standards-suggestions.service';
import {
  AdoptionSuggestions, AnalysisView, EvidenceSuggestion, RefusalReason, SharedClause
} from '../../../standards-suggestions/standards-suggestions.types';
import { MockAuditReport } from '../../../standards-extras/standards-extras.types';
import {
  TreeNodeDialogComponent, TreeNodeDialogData, TreeNodeResult
} from '../tree-node-dialog/tree-node-dialog.component';
import { StandardsService } from '../../standards.service';
import {
  AdoptionResponse, AiDraftResponse, AlignmentReport, AuditBlancReport,
  ClauseDetail, ClauseRequest, DocumentTemplate, DossierResponse, EvidenceResponse, EvidenceType,
  ProcessTemplate, RequirementDetail, RequirementRequest, RoadmapStageResponse, RoadmapSummary,
  SectionDetail, SectionRequest, StageStatus, StandardDetail, StandardRevision, StoryboardResponse,
  UpdateStageRequest
} from '../../standards.types';

/**
 * Les rôles que `MockAuditController` accepte pour lancer un audit blanc IA.
 * Écrits ici pour ne pas proposer un bouton qu'on sait refusé ; le serveur
 * reste seul juge.
 */
/** Les documents proposés au choix d'une preuve documentaire, en une page. */
const GED_DOCUMENTS_PAGE = 100;

/**
 * Le rythme de relecture d'une analyse en cours. Mesuré en préproduction : 51 s pour
 * un document de quelques lignes, 182 s pour 20 000 caractères (ADR 0171).
 */
const ANALYSIS_POLL_MS = 5000;

/** Les extensions d'image : une image ne produit aucune suggestion (aucun modèle de vision). */
const IMAGE_EXTENSIONS = ['jpg', 'jpeg', 'png', 'webp', 'gif', 'bmp', 'tif', 'tiff', 'heic'];

/** D'où vient le document d'une preuve DOCUMENT : la GED existante, ou un fichier déposé ici. */
export type EvidenceSource = 'GED' | 'UPLOAD';

/** Ce qu'une analyse a donné, gardé à l'écran jusqu'au rechargement de la page. */
export interface AnalysisNote {
  analysisId: string;
  evidenceId: string;
  requirementCode: string;
  running: boolean;
  /** `ok` : des suggestions à valider ; `info` : rien à proposer ; `warn` : l'analyse n'a pas abouti. */
  tone: 'ok' | 'info' | 'warn';
  text: string;
}

const MOCK_AUDIT_ROLES = [
  'quality_manager', 'director_quality', 'auditor', 'admin', 'admin_tenant', 'super_admin'
];

@Component({
  selector: 'qos-standards-detail',
  templateUrl: './standards-detail.component.html',
  styleUrls: ['./standards-detail.component.scss'],
  standalone: false
})
export class StandardsDetailComponent implements OnInit, OnDestroy {

  adoptionId!: string;
  loading = true;
  error?: string;

  adoption?: AdoptionResponse;
  standard?: StandardDetail;
  alignment?: AlignmentReport;
  roadmap?: RoadmapSummary;
  audit?: AuditBlancReport;
  /** L'analyse d'écarts par règles n'a pas pu être lue : on le dit, on propose de relancer. */
  auditFailed = false;
  evidence: EvidenceResponse[] = [];

  /** Audit blanc IA (ADR 0033) : exécutions passées de CETTE adoption, la plus récente d'abord. */
  mockAuditRuns: MockAuditReport[] = [];
  mockAuditRunning = false;
  mockAuditError?: string;
  /** Faute de rôle lisible (dev, claims absents) on n'ampute pas l'écran : le serveur tranche. */
  canRunMockAudit = true;

  dossier?: DossierResponse;
  generatingDossier = false;

  storyboard?: StoryboardResponse;
  generatingStoryboard = false;

  docTemplates: DocumentTemplate[] = [];
  processTemplates: ProcessTemplate[] = [];
  revisions: StandardRevision[] = [];

  aiDraft?: AiDraftResponse;
  generatingDraftId?: string;

  // Formulaire de liaison de preuve.
  linkRequirementId = '';
  /** L'exigence retenue parmi celles proposées pour la pièce en cours (ADR 0181). */
  private pickedProposal = '';
  linkEvidenceType: EvidenceType = 'DOCUMENT';
  linkNote = '';
  linkUri = '';
  /** Document de la GED désigné par une preuve de type DOCUMENT (sa référence). */
  linkDocumentId = '';
  gedDocuments: DocumentResponse[] = [];
  private gedLoaded = false;
  /** Les documents de preuves hors de cette page, et ceux déjà demandés. */
  private readonly linkedDocuments = new Map<string, DocumentResponse>();
  private readonly requestedDocuments = new Set<string>();
  linking = false;
  /** Les autres normes que la personne a cochées pour la même pièce (ADR 0183). */
  sharedPicks: SharedClause[] = [];
  /** La pièce : document déjà dans la GED, ou fichier déposé depuis cet écran. */
  evidenceSource: EvidenceSource = 'GED';
  uploadFile: File | null = null;
  /** Les extensions que la GED accepte, pour le sélecteur de fichier. */
  uploadAccept = '';
  /** Proposer l'analyse IA au moment de lier : elle cherche les clauses équivalentes des autres normes. */
  analyzeWithAi = true;

  /** Les suggestions nées des preuves de cette norme, et sa conformité (prouvé, suggéré en attente). */
  adoptionSuggestions?: AdoptionSuggestions;
  selectedSuggestion: EvidenceSuggestion | null = null;
  deciding = false;
  readonly canDecide: boolean;
  /** Une ligne par analyse lancée ou retrouvée en cours, la plus récente d'abord. */
  analysisNotes: AnalysisNote[] = [];
  private pollSub?: Subscription;

  // Onglet actif (piloté pour le saut « Couvrir cet écart »).
  selectedTab = 0;
  /**
   * Index de l'onglet « Mes preuves » dans le mat-tab-group (ordre statique) :
   * Exigences, Bibliotheque, Cartographie, Roadmap, Audit blanc, Mes preuves.
   * Il valait 4, soit l'onglet « Audit blanc » : « Couvrir cet ecart » laissait
   * donc le lecteur sur la page d'ou il venait de cliquer.
   */
  private readonly EVIDENCE_TAB_INDEX = 5;

  readonly stageStatuses: StageStatus[] = ['NOT_STARTED', 'IN_PROGRESS', 'DONE', 'SKIPPED'];
  readonly evidenceTypes: EvidenceType[] = [
    'DOCUMENT', 'AUDIT', 'CAPA', 'PDCA_CYCLE', 'ISHIKAWA', 'FIVES_AUDIT',
    'TRAINING_RECORD', 'KPI_RECORD', 'EXTERNAL_FILE', 'OTHER'
  ];

  constructor(
    private readonly route: ActivatedRoute,
    private readonly svc: StandardsService,
    private readonly auth: AuthService,
    private readonly dialog: MatDialog,
    private readonly snack: MatSnackBar,
    private readonly router: Router,
    private readonly extras: StandardsExtrasService,
    private readonly documents: DocumentsService,
    private readonly suggestions: StandardsSuggestionsService
  ) {
    this.canDecide = this.auth.hasAnyRole(DECIDE_ROLES);
  }

  ngOnInit(): void {
    this.adoptionId = this.route.snapshot.paramMap.get('id')!;
    this.canRunMockAudit = this.hasAuditRole();
    this.reloadAll();
    this.loadGedDocuments();
    this.loadUploadPolicy();
    this.loadSuggestions();
    this.resumeRunningAnalyses();
  }

  ngOnDestroy(): void {
    this.pollSub?.unsubscribe();
  }

  /** Les extensions que la GED accepte ; illisible, le sélecteur n'en filtre aucune et la GED tranche. */
  private loadUploadPolicy(): void {
    this.documents.uploadPolicy().subscribe({
      next: p => this.uploadAccept = p.allowedExtensions.map(e => '.' + e).join(','),
      error: e => console.warn('[standards-detail] upload policy failed', e?.status)
    });
  }

  /**
   * Les documents de la GED qu'une preuve de type DOCUMENT peut désigner. Sans
   * cette référence, la preuve ne pointe vers aucun contenu lisible et aucune
   * suggestion de rattachement ne peut en naître (ADR 0165).
   */
  private loadGedDocuments(): void {
    this.documents.search({ view: 'ALL' }, 0, GED_DOCUMENTS_PAGE).subscribe({
      next: page => { this.gedDocuments = page.content; this.gedLoaded = true; this.resolveLinkedDocuments(); },
      error: e => {
        console.warn('[standards-detail] GED documents failed', e?.status);
        this.gedLoaded = true;
        this.resolveLinkedDocuments();
      }
    });
  }

  /**
   * Va chercher, un par un, les documents que des preuves désignent hors de la page
   * chargée. Une référence qui n'est pas un document (une CAPA posée par l'API) reste
   * introuvable, et n'est demandée qu'une fois.
   */
  private resolveLinkedDocuments(): void {
    if (!this.gedLoaded) return;
    for (const ev of this.evidence) {
      const id = ev.evidenceRefId;
      if (!id || this.requestedDocuments.has(id) || this.gedDocumentOf(ev)) continue;
      this.requestedDocuments.add(id);
      this.documents.get(id).subscribe({
        next: d => this.linkedDocuments.set(id, d),
        error: e => console.warn('[standards-detail] linked document failed', e?.status)
      });
    }
  }

  /** Les rôles habilités à déclencher l'audit blanc IA (miroir de `MockAuditController`). */
  private hasAuditRole(): boolean {
    const roles = this.auth.snapshot()?.roles ?? [];
    return roles.length === 0 || roles.some(r => MOCK_AUDIT_ROLES.includes(r));
  }

  private reloadAll(): void {
    this.loading = true;
    this.svc.getAdoption(this.adoptionId).subscribe({
      next: a => {
        this.adoption = a;
        // Chaque sous-chargement porte son propre `error` arm : sans lui, un échec
        // (notamment un 504 sur les rapports adossés à l'IA) remontait en erreur
        // non gérée (console) et figeait la section. On dégrade en silence (warn).
        this.svc.getStandardDetail(a.standardId).subscribe({
          next: s => this.standard = s,
          error: e => console.warn('[standards-detail] getStandardDetail failed', e?.status)
        });
        this.svc.listDocumentTemplates(a.standardId).subscribe({
          next: d => this.docTemplates = d,
          error: e => console.warn('[standards-detail] listDocumentTemplates failed', e?.status)
        });
        this.svc.listProcessTemplates(a.standardId).subscribe({
          next: p => this.processTemplates = p,
          error: e => console.warn('[standards-detail] listProcessTemplates failed', e?.status)
        });
        this.svc.listRevisions(a.standardId).subscribe({
          next: r => this.revisions = r,
          error: e => console.warn('[standards-detail] listRevisions failed', e?.status)
        });
        this.loadReports();
        this.loading = false;
      },
      error: () => { this.error = $localize`:@@standards.detail.load-error:Impossible de charger l'adoption.`; this.loading = false; }
    });
  }

  private loadReports(): void {
    // getAlignment/getAuditBlanc sont adossés à l'IA (Ollama) → potentiellement
    // lents/504 à froid : chaque subscribe a un `error` arm pour ne jamais laisser
    // remonter une erreur non gérée (cf. recette : 504 → erreur console).
    this.svc.getAlignment(this.adoptionId).subscribe({
      next: r => this.alignment = r,
      error: e => console.warn('[standards-detail] getAlignment failed', e?.status)
    });
    this.svc.getRoadmap(this.adoptionId).subscribe({
      next: r => this.roadmap = r,
      error: e => console.warn('[standards-detail] getRoadmap failed', e?.status)
    });
    this.loadAuditBlanc();
    this.loadMockAuditRuns();
    this.svc.listEvidence(this.adoptionId).subscribe({
      next: r => { this.evidence = r; this.resolveLinkedDocuments(); },
      error: e => console.warn('[standards-detail] listEvidence failed', e?.status)
    });
  }

  // ---- Audit blanc ----

  /**
   * L'analyse d'écarts par règles. Son échec laissait l'onglet VIDE, sans un mot
   * : on retient le refus pour pouvoir le dire et le relancer.
   */
  loadAuditBlanc(): void {
    this.auditFailed = false;
    this.svc.getAuditBlanc(this.adoptionId).subscribe({
      next: r => this.audit = r,
      error: e => {
        console.warn('[standards-detail] getAuditBlanc failed', e?.status);
        this.auditFailed = true;
      }
    });
  }

  /** Les audits blancs IA déjà passés sur cette adoption (relecture, deep link). */
  private loadMockAuditRuns(): void {
    this.extras.mockAuditHistory(this.adoptionId).subscribe({
      next: runs => this.mockAuditRuns = runs,
      error: e => console.warn('[standards-detail] mockAuditHistory failed', e?.status)
    });
  }

  /**
   * Lance un audit blanc IA sur cette norme adoptée (§8.4 onglet 7, ADR 0033) et
   * ouvre son rapport.
   *
   * <p>La capacité existait, sans porte depuis la fiche de la norme : il fallait
   * passer par le hub IMS et y re-sélectionner l'adoption qu'on avait sous les
   * yeux. Le rapport vit dans son écran dédié — un audit blanc se partage par
   * son URL et se relit plus tard.
   */
  runMockAudit(): void {
    if (this.mockAuditRunning) return;
    this.mockAuditRunning = true;
    this.mockAuditError = undefined;
    this.extras.runMockAudit(this.adoptionId)
      .pipe(finalize(() => this.mockAuditRunning = false))
      .subscribe({
        next: report => this.openMockAudit(report.id),
        error: err => this.mockAuditError = this.mockAuditErrorMessage(err)
      });
  }

  openMockAudit(runId: string): void {
    this.router.navigate(['/standards-ims', 'audit-blanc-ia', this.adoptionId, runId]);
  }

  /** Niveau de préparation d'une exécution, en pourcentage entier. */
  readinessLabel(readiness: number): string {
    return `${Math.round(readiness)} %`;
  }

  private mockAuditErrorMessage(err: unknown): string {
    const status = (err as { status?: number } | null)?.status;
    if (status === 409) {
      return $localize`:@@standards.detail.mock-audit-no-clause:Cette norme adoptée n'expose aucune clause exploitable : chargez son référentiel avant de lancer un audit blanc IA.`;
    }
    if (status === 403) {
      return $localize`:@@standards.detail.mock-audit-forbidden:Lancer un audit blanc IA relève du pilotage qualité : demandez-le au manager qualité ou à l'auditeur.`;
    }
    return safeErrorMessage(err,
      $localize`:@@standards.detail.mock-audit-failed:L'audit blanc IA n'a pas pu être lancé. Réessayez dans quelques minutes.`);
  }

  /** Ensemble des IDs d'exigences couvertes par au moins une preuve (vue Exigences). */
  get coveredRequirementIds(): Set<string> {
    return new Set(this.evidence.map(e => e.requirementId));
  }

  // ---- Roadmap ----

  changeStageStatus(stage: RoadmapStageResponse, status: StageStatus): void {
    if (stage.status === status) return;
    this.patchStage(stage, { status },
      $localize`:@@standards.detail.stage-updated:Étape ${stage.stepNumber}:step: → ${status}:status:`);
  }

  /**
   * Le responsable d'une étape est une personne de l'annuaire, choisie dans la
   * liste déroulante — pas un rôle écrit à la main. Le rôle type du modèle
   * (« Pilote certif », « Direction ») reste affiché en indication : il dit
   * quelle fonction est attendue, l'annuaire dit qui l'assume ici.
   */
  changeStageOwner(stage: RoadmapStageResponse, user: DirectoryUser | null): void {
    // Vider la case ne retire pas le responsable : le serveur n'applique que les
    // champs renseignes, et un `null` y serait un appel sans effet. On s'abstient
    // donc plutot que de laisser croire a un retrait qui n'a pas eu lieu.
    const assigneeId = user?.accountId;
    if (!assigneeId || stage.assigneeId === assigneeId) return;
    this.patchStage(stage, { assigneeId },
      $localize`:@@standards.detail.stage-owner-updated:Responsable de l'étape ${stage.stepNumber}:step: enregistré`);
  }

  /**
   * L'échéance remplace la durée indicative du modèle : une durée (« 3-5 sem »)
   * ne dit pas quand l'étape doit être finie, et c'est la seule chose qu'un
   * pilote de certification a besoin de lire dans ce tableau.
   */
  changeStageDeadline(stage: RoadmapStageResponse, valeur: Date | null): void {
    // Meme raison que pour le responsable : une echeance ne s'effface pas d'ici.
    const plannedEndDate = StandardsDetailComponent.enDateIso(valeur);
    if (!plannedEndDate || stage.plannedEndDate === plannedEndDate) return;
    this.patchStage(stage, { plannedEndDate },
      $localize`:@@standards.detail.stage-deadline-updated:Échéance de l'étape ${stage.stepNumber}:step: enregistrée`);
  }

  /** L'échéance du serveur en {@code Date} locale, pour le calendrier. */
  dateDeEcheance(stage: RoadmapStageResponse): Date | null {
    return StandardsDetailComponent.enDateLocale(stage.plannedEndDate);
  }

  /** Une seule écriture, un seul rechargement : les trois cases le partagent. */
  private patchStage(
    stage: RoadmapStageResponse,
    patch: UpdateStageRequest,
    message: string
  ): void {
    this.svc.updateStage(this.adoptionId, stage.id, patch).subscribe({
      next: () => {
        this.snack.open(message, $localize`:@@common.ok:OK`, { duration: 2000 });
        this.svc.getRoadmap(this.adoptionId).subscribe({
          next: r => this.roadmap = r,
          error: e => console.warn('[standards-detail] getRoadmap reload failed', e?.status)
        });
      },
      error: () => this.snack.open($localize`:@@standards.detail.stage-update-error:Échec de la mise à jour`, $localize`:@@common.close:Fermer`, { duration: 3000 })
    });
  }

  /**
   * Le calendrier Material porte un {@code Date} ; le serveur attend
   * « aaaa-mm-jj ». La conversion lit les composantes LOCALES : passer par
   * {@code toISOString} reculerait la date d'un jour à l'ouest de Greenwich.
   */
  private static enDateIso(valeur: Date | null): string | null {
    if (!(valeur instanceof Date) || Number.isNaN(valeur.getTime())) return null;
    const mois = String(valeur.getMonth() + 1).padStart(2, '0');
    const jour = String(valeur.getDate()).padStart(2, '0');
    return `${valeur.getFullYear()}-${mois}-${jour}`;
  }

  /** L'inverse, composante par composante — même piège de fuseau. */
  private static enDateLocale(valeur: string | null | undefined): Date | null {
    if (!valeur) return null;
    const parties = /^(\d{4})-(\d{2})-(\d{2})/.exec(valeur);
    if (!parties) return null;
    return new Date(+parties[1], +parties[2] - 1, +parties[3]);
  }

  // ---- Arborescence d'un référentiel du tenant (§8) ----

  /**
   * Recharge la fiche après chaque écriture au lieu de retoucher l'arbre en
   * mémoire. Reconstruire côté client ferait diverger l'écran de la base au
   * premier cas non prévu — ordre d'insertion, code normalisé par le serveur.
   */
  private reloadStandard(): void {
    const standardId = this.standard?.id ?? this.adoption?.standardId;
    if (!standardId) return;
    this.svc.getStandardDetail(standardId).subscribe({
      next: s => this.standard = s,
      error: e => console.warn('[standards-detail] reload standard failed', e?.status)
    });
  }

  addSection(): void {
    this.editNode({ level: 'SECTION' }, req =>
      this.svc.addSection(this.standard!.id, req as SectionRequest));
  }

  editSection(sec: SectionDetail): void {
    this.editNode({ level: 'SECTION', node: sec }, req =>
      this.svc.updateSection(this.standard!.id, sec.id, req as SectionRequest));
  }

  addClause(sec: SectionDetail): void {
    this.editNode({ level: 'CLAUSE' }, req =>
      this.svc.addClause(this.standard!.id, sec.id, req as ClauseRequest));
  }

  editClause(cl: ClauseDetail): void {
    this.editNode({ level: 'CLAUSE', node: cl }, req =>
      this.svc.updateClause(this.standard!.id, cl.id, req as ClauseRequest));
  }

  addRequirement(cl: ClauseDetail): void {
    this.editNode({ level: 'REQUIREMENT' }, req =>
      this.svc.addRequirement(this.standard!.id, cl.id, req as RequirementRequest));
  }

  editRequirement(r: RequirementDetail): void {
    this.editNode({ level: 'REQUIREMENT', node: r }, req =>
      this.svc.updateRequirement(this.standard!.id, r.id, req as RequirementRequest));
  }

  /**
   * Supprimer une section emporte ses clauses, et une clause ses exigences : on
   * demande confirmation en DISANT ce qui part, plutôt qu'un « êtes-vous sûr ? »
   * que personne ne lit.
   */
  deleteSection(sec: SectionDetail): void {
    const count = sec.clauses.length;
    this.confirmThenWrite(
      $localize`:@@standards.tree.confirm-section:Supprimer la section ${sec.code}:code: et les ${count}:count: clauses qu'elle contient ?`,
      () => this.svc.deleteSection(this.standard!.id, sec.id));
  }

  deleteClause(cl: ClauseDetail): void {
    const count = cl.requirements.length;
    this.confirmThenWrite(
      $localize`:@@standards.tree.confirm-clause:Supprimer la clause ${cl.code}:code: et les ${count}:count: exigences qu'elle contient ?`,
      () => this.svc.deleteClause(this.standard!.id, cl.id));
  }

  deleteRequirement(r: RequirementDetail): void {
    this.confirmThenWrite(
      $localize`:@@standards.tree.confirm-requirement:Supprimer l'exigence ${r.code}:code: ?`,
      () => this.svc.deleteRequirement(this.standard!.id, r.id));
  }

  private editNode(data: TreeNodeDialogData,
                   write: (req: TreeNodeResult) => Observable<void>): void {
    this.dialog.open(TreeNodeDialogComponent, { data, autoFocus: 'dialog' })
      .afterClosed()
      .subscribe(req => {
        if (req) this.write(write(req));
      });
  }

  private confirmThenWrite(question: string, write: () => Observable<void>): void {
    if (!confirm(question)) return;
    this.write(write());
  }

  private write(call: Observable<void>): void {
    call.subscribe({
      next: () => this.reloadStandard(),
      error: e => this.snack.open(this.treeErrorMessage(e?.status),
        $localize`:@@common.close:Fermer`, { duration: 4000 })
    });
  }

  /**
   * 409 et 403 appellent deux gestes différents — changer de code, ou renoncer
   * parce que la norme vient de la plateforme. Les confondre laisserait
   * l'utilisateur relancer indéfiniment une action qui n'aboutira jamais.
   */
  private treeErrorMessage(status: number | undefined): string {
    if (status === 409) {
      return $localize`:@@standards.tree.error-conflict:Ce code est déjà pris à ce niveau.`;
    }
    if (status === 403) {
      return $localize`:@@standards.tree.error-platform:Une norme de la plateforme ne se modifie pas.`;
    }
    return $localize`:@@standards.tree.error-generic:Modification impossible pour le moment.`;
  }

  // ---- Preuves ----

  /** Saute à l'onglet « Mes preuves » avec l'exigence pré-sélectionnée (boucle de remédiation). */
  coverRequirement(requirementId: string): void {
    this.linkRequirementId = requirementId;
    this.selectedTab = this.EVIDENCE_TAB_INDEX;
  }

  linkEvidence(): void {
    if (!this.linkRequirementId) {
      this.snack.open($localize`:@@standards.detail.select-requirement:Sélectionnez une exigence`, $localize`:@@common.ok:OK`, { duration: 2500 });
      return;
    }
    if (this.isUpload) {
      this.uploadEvidence();
      return;
    }
    const linkedBy = this.auth.snapshot()?.userId;
    if (!linkedBy) {
      this.snack.open($localize`:@@standards.detail.session-expired-short:Session expirée`, $localize`:@@common.close:Fermer`, { duration: 3000 });
      return;
    }
    if (!this.linkDocumentId && !this.linkUri.trim()) {
      this.snack.open(this.pieceRequired, $localize`:@@common.ok:OK`, { duration: 3500 });
      return;
    }
    this.linking = true;
    const picks = this.sharedPicks;
    const note = this.linkNote || undefined;
    this.svc.linkEvidence(this.adoptionId, {
      requirementId: this.linkRequirementId,
      evidenceType: this.linkEvidenceType,
      note: this.linkNote || undefined,
      evidenceUri: this.linkUri.trim() || undefined,
      evidenceRefId: this.linkDocumentId || undefined,
      linkedBy
    }).subscribe({
      next: ev => {
        this.linking = false;
        this.resetLinkForm();
        this.snack.open($localize`:@@standards.detail.evidence-linked:Preuve liée — scores recalculés`, $localize`:@@common.ok:OK`, { duration: 2500 });
        this.loadReports();
        if (ev.evidenceType === 'DOCUMENT' && ev.evidenceRefId) {
          this.linkShared(ev.evidenceRefId, note, picks, () => this.analyzeEvidence(ev.id, ev.requirementCode));
        }
      },
      error: err => {
        this.linking = false;
        const msg = err?.status === 409
          ? $localize`:@@standards.detail.evidence-conflict:Cette preuve est déjà liée à cette exigence`
          : err?.status === 422
            ? this.pieceRequired
            : $localize`:@@standards.detail.evidence-link-error:Échec de la liaison de preuve`;
        this.snack.open(msg, $localize`:@@common.close:Fermer`, { duration: 3000 });
      }
    });
  }

  /** Une preuve sans pièce ne prouve rien : le serveur la refuse, l'écran le dit avant. */
  private readonly pieceRequired =
    $localize`:@@standards.detail.evidence-piece-required:Joignez la preuve : un document de la GED, un fichier ou un lien`;

  /** Le fichier de la preuve est déposé ici plutôt que choisi dans la GED, quel que soit son type. */
  get isUpload(): boolean {
    return this.evidenceSource === 'UPLOAD';
  }

  /** Le document de la GED que cette preuve désigne, une fois chargé. */
  gedDocumentOf(ev: EvidenceResponse): DocumentResponse | undefined {
    return this.gedDocuments.find(d => d.id === ev.evidenceRefId)
      ?? this.linkedDocuments.get(ev.evidenceRefId ?? '');
  }

  /** L'exigence à partager avec d'autres normes : il faut un document, déjà choisi. */
  get shareableRequirementId(): string {
    const piece = this.isUpload ? !!this.uploadFile : !!this.linkDocumentId;
    return this.linkEvidenceType === 'DOCUMENT' && piece ? this.linkRequirementId : '';
  }

  /**
   * Lie la pièce aux autres normes cochées, puis passe la main à l'analyse : elle ne doit pas
   * reproposer une clause que la personne vient de choisir. La première preuve reste acquise.
   */
  private linkShared(documentId: string, note: string | undefined, picks: SharedClause[], then: () => void): void {
    if (!picks.length) {
      then();
      return;
    }
    this.suggestions.linkShared(documentId, note, picks).subscribe({
      next: r => {
        this.snack.open($localize`:@@standards.detail.shared-linked:Preuve liée aussi à ${r.created}:count: exigence(s) d'autres normes`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
        then();
      },
      error: () => {
        this.snack.open($localize`:@@standards.detail.shared-error:La preuve est liée à cette norme, mais pas aux autres normes cochées : réessayez depuis chacune d'elles.`,
          $localize`:@@common.close:Fermer`, { duration: 6000 });
        then();
      }
    });
  }

  /** L'analyse IA ne concerne qu'une preuve documentaire. */
  get canAnalyze(): boolean {
    return this.linkEvidenceType === 'DOCUMENT' && this.standard?.aiTextAllowed !== false;
  }

  /** Le fichier choisi est une image : l'IA lit le texte d'un document, pas une photo. */
  get uploadIsImage(): boolean {
    const f = this.uploadFile;
    if (!f) return false;
    if (f.type?.toLowerCase().startsWith('image/')) return true;
    const dot = f.name.lastIndexOf('.');
    return dot >= 0 && IMAGE_EXTENSIONS.includes(f.name.slice(dot + 1).toLowerCase());
  }

  onFileChosen(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.uploadFile = input.files?.[0] ?? null;
    this.forgetProposal();
  }

  pickProposal(requirementId: string): void {
    this.linkRequirementId = requirementId;
    this.pickedProposal = requirementId;
  }

  /** Une exigence proposée pour une pièce ne vaut plus quand la pièce change ; un choix à la main reste. */
  forgetProposal(): void {
    if (this.linkRequirementId === this.pickedProposal) {
      this.linkRequirementId = '';
    }
    this.pickedProposal = '';
  }

  /**
   * Le fichier entre dans la GED, avec ses contrôles (type, signature binaire, taille,
   * empreinte), puis il est lié à l'exigence sous le type de preuve choisi.
   */
  private uploadEvidence(): void {
    const file = this.uploadFile;
    if (!file) {
      this.snack.open($localize`:@@standards.detail.upload-choose-file:Choisissez un fichier à déposer`, $localize`:@@common.ok:OK`, { duration: 2500 });
      return;
    }
    this.linking = true;
    const analyzable = this.canAnalyze;
    const picks = this.sharedPicks;
    const note = this.linkNote || undefined;
    this.svc.uploadEvidence(this.adoptionId, this.linkRequirementId, this.linkEvidenceType, file,
      this.linkNote || undefined).subscribe({
      next: up => {
        this.linking = false;
        this.resetLinkForm();
        this.snack.open(
          $localize`:@@standards.detail.upload-done:Fichier déposé dans la GED (${up.documentCode}:code:) et lié comme preuve`,
          $localize`:@@common.ok:OK`, { duration: 3000 });
        this.loadReports();
        this.loadGedDocuments();
        this.linkShared(up.documentId, note, picks, () => {
          if (this.analyzeWithAi && analyzable) {
            this.analyzeEvidence(up.evidenceId, up.requirementCode);
          }
        });
      },
      error: err => {
        this.linking = false;
        this.snack.open(this.uploadErrorMessage(err), $localize`:@@common.close:Fermer`, { duration: 5000 });
      }
    });
  }

  private uploadErrorMessage(err: unknown): string {
    const e = err as { status?: number; error?: { detail?: string; type?: string } } | null;
    if (e?.status === 403) {
      return $localize`:@@standards.detail.upload-forbidden:Déposer un fichier dans la GED relève du pilotage qualité : demandez-le au manager qualité.`;
    }
    if (e?.status === 409 && e.error?.type?.endsWith('adoption-conflict')) {
      return $localize`:@@standards.detail.file-already-linked:Ce fichier est déjà lié à cette exigence : rien n'a été ajouté.`;
    }
    if (e?.status === 413) {
      return $localize`:@@standards.detail.upload-too-large:Ce fichier dépasse la taille admise par la GED.`;
    }
    if (e?.status === 400 && e.error?.detail) {
      return $localize`:@@standards.detail.upload-rejected:Fichier refusé par la GED : ${e.error.detail}:detail:`;
    }
    return $localize`:@@standards.detail.upload-error:Le fichier n'a pas pu être déposé.`;
  }

  private resetLinkForm(): void {
    this.linkNote = ''; this.linkUri = ''; this.linkRequirementId = ''; this.linkDocumentId = '';
    this.uploadFile = null;
  }

  // ---- Analyse IA et suggestions (ADR 0165, ADR 0171) ----

  /**
   * L'IA cherche les clauses équivalentes des autres normes adoptées que ce document
   * pourrait couvrir. Le rattachement est déjà acquis ; l'analyse tourne en
   * arrière-plan et l'écran la relit jusqu'à son terme.
   */
  private analyzeEvidence(evidenceId: string, requirementCode: string): void {
    if (!this.analyzeWithAi) {
      return;
    }
    this.suggestions.analyze(this.adoptionId, evidenceId).subscribe({
      next: a => this.track(a, requirementCode),
      error: () => this.analysisNotes = [{
        analysisId: '', evidenceId, requirementCode, running: false, tone: 'warn',
        text: $localize`:@@standards.detail.analysis-not-started:L'analyse IA n'a pas pu être lancée.`
      }, ...this.analysisNotes]
    });
  }

  /** Retrouve, après un rechargement, les analyses encore en cours de cette norme. */
  private resumeRunningAnalyses(): void {
    this.suggestions.runningAnalyses(this.adoptionId).subscribe({
      next: list => list.forEach(a => this.track(a, '')),
      error: e => console.warn('[standards-detail] running analyses failed', e?.status)
    });
  }

  private track(a: AnalysisView, requirementCode: string): void {
    const note = this.noteOf(a, requirementCode);
    this.analysisNotes = [note, ...this.analysisNotes.filter(n => n.analysisId !== a.id)];
    if (a.status === 'RUNNING') {
      this.startPolling();
    } else if (a.status === 'DONE' && a.proposed > 0) {
      this.loadSuggestions();
    }
  }

  get runningCount(): number {
    return this.analysisNotes.filter(n => n.running).length;
  }

  private startPolling(): void {
    if (this.pollSub && !this.pollSub.closed) {
      return;
    }
    this.pollSub = timer(ANALYSIS_POLL_MS, ANALYSIS_POLL_MS).subscribe(() => this.pollOnce());
  }

  /** Relit chaque analyse en cours ; s'arrête quand aucune ne l'est plus. */
  private pollOnce(): void {
    const running = this.analysisNotes.filter(n => n.running);
    if (!running.length) {
      this.pollSub?.unsubscribe();
      return;
    }
    forkJoin(running.map(n => this.suggestions.analysis(n.analysisId))).subscribe({
      next: views => {
        let proposed = false;
        for (const v of views) {
          const previous = this.analysisNotes.find(n => n.analysisId === v.id);
          const note = this.noteOf(v, previous?.requirementCode ?? '');
          this.analysisNotes = this.analysisNotes.map(n => n.analysisId === v.id ? note : n);
          proposed = proposed || (v.status === 'DONE' && v.proposed > 0);
        }
        if (proposed) {
          this.loadSuggestions();
        }
        if (!this.runningCount) {
          this.pollSub?.unsubscribe();
        }
      },
      error: e => console.warn('[standards-detail] analysis poll failed', e?.status)
    });
  }

  /** Ce que dit l'écran d'une analyse, selon son état et ce qu'elle a donné. */
  private noteOf(a: AnalysisView, requirementCode: string): AnalysisNote {
    const base = { analysisId: a.id, evidenceId: a.evidenceId, requirementCode };
    if (a.status === 'RUNNING') {
      return { ...base, running: true, tone: 'info',
        text: $localize`:@@standards.detail.analysis-running:Analyse IA en cours : sur un long document, elle peut prendre quelques minutes.` };
    }
    if (a.status === 'FAILED') {
      const text = a.failure === 'SATURATED' || a.failure === 'TENANT_BUSY'
        ? $localize`:@@standards.detail.analysis-busy:Trop d'analyses sont déjà en cours : l'analyse n'a pas été lancée.`
        : a.failure === 'EXPIRED'
          ? $localize`:@@standards.detail.analysis-expired:L'analyse a dépassé son délai et n'aboutira plus.`
          : $localize`:@@standards.detail.analysis-failed:L'analyse IA n'a pas abouti.`;
      return { ...base, running: false, tone: 'warn', text };
    }
    switch (a.outcome) {
      case 'PROPOSED':
        return { ...base, running: false, tone: 'ok',
          text: $localize`:@@standards.detail.analysis-proposed:Ce document pourrait couvrir d'autres normes : ${a.proposed}:count: suggestion(s) à valider ci-dessous.` };
      case 'NO_CANDIDATE':
        return { ...base, running: false, tone: 'info',
          text: $localize`:@@standards.detail.analysis-no-candidate:Aucune autre clause équivalente à proposer dans vos normes adoptées : rien à analyser.` };
      case 'DOCUMENT_UNREADABLE':
        return { ...base, running: false, tone: 'warn',
          text: $localize`:@@standards.detail.analysis-unreadable:Le texte de ce document n'a pas pu être lu : une image ou un scan ne produit aucune suggestion.` };
      default:
        return { ...base, running: false, tone: 'info',
          text: $localize`:@@standards.detail.analysis-nothing:L'IA n'a trouvé aucune clause d'une autre norme que ce document couvre.` };
    }
  }

  /** Les suggestions nées des preuves de cette norme, et sa conformité. */
  private loadSuggestions(): void {
    this.suggestions.forAdoption(this.adoptionId).subscribe({
      next: r => {
        this.adoptionSuggestions = r;
        const id = this.selectedSuggestion?.id;
        this.selectedSuggestion = r.pending.find(p => p.id === id) ?? r.pending[0] ?? null;
      },
      error: e => console.warn('[standards-detail] suggestions failed', e?.status)
    });
  }

  get pendingSuggestions(): EvidenceSuggestion[] {
    return this.adoptionSuggestions?.pending ?? [];
  }

  get pendingBadgeLabel(): string {
    return $localize`:@@standards.detail.badge-pending:${this.pendingSuggestions.length}:count: suggestion(s) en attente de validation`;
  }

  get runningBadgeLabel(): string {
    return $localize`:@@standards.detail.badge-running:Analyse IA en cours`;
  }

  selectSuggestion(s: EvidenceSuggestion): void {
    this.selectedSuggestion = s;
  }

  acceptSuggestion(): void {
    this.decide(s => this.suggestions.accept(s.id),
      $localize`:@@standards-suggestions.done.accepted:Suggestion acceptée : la preuve est rattachée.`);
  }

  acceptSuggestionAsPartial(): void {
    this.decide(s => this.suggestions.acceptAsPartial(s.id),
      $localize`:@@standards-suggestions.done.partial:Suggestion acceptée comme partielle.`);
  }

  refuseSuggestion(reason: RefusalReason): void {
    this.decide(s => this.suggestions.refuse(s.id, reason),
      $localize`:@@standards-suggestions.done.refused:Suggestion refusée.`);
  }

  private decide(call: (s: EvidenceSuggestion) => Observable<EvidenceSuggestion>, done: string): void {
    const s = this.selectedSuggestion;
    if (!s || this.deciding) {
      return;
    }
    this.deciding = true;
    call(s).subscribe({
      next: () => {
        this.deciding = false;
        this.selectedSuggestion = null;
        this.snack.open(done, $localize`:@@common.ok:OK`, { duration: 3000 });
        this.loadSuggestions();
        this.loadReports();
      },
      error: err => {
        this.deciding = false;
        const msg = err?.status === 409 && err?.error?.detail
          ? err.error.detail
          : $localize`:@@standards-suggestions.error.decide:La décision n'a pas pu être enregistrée.`;
        this.snack.open(msg, $localize`:@@common.close:Fermer`, { duration: 5000 });
      }
    });
  }

  suggestionClause(s: EvidenceSuggestion): string { return clauseLabel(s.targetStandardCode, s.targetClauseCode); }
  suggestionVerdict(s: EvidenceSuggestion): string { return verdictLabel(s.verdict); }

  unlinkEvidence(ev: EvidenceResponse): void {
    this.svc.unlinkEvidence(this.adoptionId, ev.id).subscribe({
      next: () => {
        this.snack.open($localize`:@@standards.detail.evidence-unlinked:Preuve retirée`, $localize`:@@common.ok:OK`, { duration: 2000 });
        this.loadReports();
      },
      error: () => this.snack.open($localize`:@@standards.detail.evidence-unlink-error:Échec du retrait`, $localize`:@@common.close:Fermer`, { duration: 3000 })
    });
  }

  // ---- Dossier ----

  generateDossier(): void {
    this.generatingDossier = true;
    this.svc.generateDossier(this.adoptionId).subscribe({
      next: d => {
        this.dossier = d;
        this.generatingDossier = false;
        this.snack.open($localize`:@@standards.detail.dossier-success:Dossier généré et ancré (SHA-256)`, $localize`:@@common.ok:OK`, { duration: 2500 });
      },
      error: () => {
        this.generatingDossier = false;
        this.snack.open($localize`:@@standards.detail.dossier-error:Échec de la génération du dossier`, $localize`:@@common.close:Fermer`, { duration: 3000 });
      }
    });
  }

  generateStoryboard(): void {
    this.generatingStoryboard = true;
    this.svc.generateStoryboard(this.adoptionId).subscribe({
      next: s => {
        this.storyboard = s;
        this.generatingStoryboard = false;
      },
      error: () => {
        this.generatingStoryboard = false;
        this.snack.open($localize`:@@standards.detail.storyboard-unavailable:Récit IA indisponible (ai-service / Ollama)`, $localize`:@@common.close:Fermer`, { duration: 3500 });
      }
    });
  }

  downloadDossier(): void {
    if (!this.dossier) return;
    const blob = new Blob([this.dossier.htmlContent], { type: 'text/html;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = this.dossier.fileName;
    a.click();
    URL.revokeObjectURL(url);
  }

  // ---- Bibliothèque documentaire ----

  downloadTemplate(t: DocumentTemplate): void {
    if (!this.adoption) return;
    this.svc.downloadDocumentTemplate(this.adoption.standardId, t.id).subscribe({
      next: resp => {
        const blob = resp.body;
        if (!blob) { return; }
        const cd = resp.headers.get('Content-Disposition') || '';
        const m = /filename="?([^"]+)"?/.exec(cd);
        const filename = m ? m[1] : `${t.code}.md`;
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url; a.download = filename; a.click();
        URL.revokeObjectURL(url);
      },
      error: () => this.snack.open($localize`:@@standards.detail.template-download-error:Téléchargement du modèle impossible`, $localize`:@@common.close:Fermer`, { duration: 3000 })
    });
  }

  // ---- Génération IA d'un brouillon (§8.8) ----

  generateAiDraft(t: DocumentTemplate): void {
    if (!this.adoption) return;
    this.generatingDraftId = t.id;
    this.aiDraft = undefined;
    this.svc.generateAiDraft(this.adoption.standardId, t.id).subscribe({
      next: r => {
        this.aiDraft = r;
        this.generatingDraftId = undefined;
        this.snack.open($localize`:@@standards.detail.ai-draft-success:Brouillon généré (${r.provider}:provider:, ${r.latencyMs}:latency: ms)`, $localize`:@@common.ok:OK`, { duration: 2500 });
      },
      error: () => {
        this.generatingDraftId = undefined;
        this.snack.open($localize`:@@standards.detail.ai-draft-unavailable:Génération IA indisponible (ai-service / Ollama)`, $localize`:@@common.close:Fermer`, { duration: 3500 });
      }
    });
  }

  // ---- helpers UI ----

  obligationClass(o: string): string {
    return o === 'MANDATORY' ? 'ob-MUST' : o === 'RECOMMENDED' ? 'ob-SHOULD' : 'ob-MAY';
  }

  obligationLabel(o: string): string {
    return o === 'MANDATORY'
      ? $localize`:@@standards.detail.obligation-mandatory:Obligatoire`
      : o === 'RECOMMENDED'
        ? $localize`:@@standards.detail.obligation-recommended:Recommandé`
        : $localize`:@@standards.detail.obligation-optional:Optionnel`;
  }

  revisionClass(status: string): string {
    return status === 'CURRENT' ? 'rev-current' : status === 'PLANNED' ? 'rev-planned' : 'rev-superseded';
  }

  clauseList(csv?: string): string[] {
    return csv ? csv.split(',').map(c => c.trim()).filter(c => c.length > 0) : [];
  }

  severityClass(sev: string): string {
    return sev === 'MAJOR' ? 'sev-crit' : sev === 'MINOR' ? 'sev-maj' : 'sev-min';
  }

  /**
   * Le terme de la certification, en clair.
   *
   * <p>Le tableau affichait le code brut du serveur — « CRITICAL », « MAJOR » —
   * et « critique » n'existe pas dans le vocabulaire d'un organisme
   * certificateur : un auditeur classe en non-conformité <b>majeure</b>
   * (bloquante jusqu'à sa levée), <b>mineure</b> (plan d'actions attendu) ou en
   * <b>observation</b> (piste d'amélioration, pas une non-conformité). Afficher
   * « critique » faisait préparer une réponse à un reproche qui ne viendra pas.
   */
  severityLabel(sev: string): string {
    return sev === 'MAJOR'
      ? $localize`:@@standards.detail.finding-major:Non-conformité majeure`
      : sev === 'MINOR'
        ? $localize`:@@standards.detail.finding-minor:Non-conformité mineure`
        : $localize`:@@standards.detail.finding-observation:Observation`;
  }

  /**
   * Le verbe de la norme, en clair.
   *
   * <p>La ligne d'exigence affichait « MUST », « SHOULD », « MAY » — des codes
   * d'énumération, non traduits, posés à cóté du texte d'une clause ISO. Or ce
   * verbe n'est pas une étiquette interne : les Directives ISO/IEC, Partie 2,
   * lui donnent un sens opposable — « doit » énonce une exigence, « devrait »
   * une recommandation, « peut » une permission. C'est lui qui décide si un
   * manquement peut être une non-conformité ; il mérite d'être lisible.
   */
  obligationVerbLabel(ob: string | undefined | null): string {
    if (ob === 'MUST') return $localize`:@@standards.detail.obligation-must:Exigée`;
    if (ob === 'SHOULD') return $localize`:@@standards.detail.obligation-should:Recommandée`;
    if (ob === 'MAY') return $localize`:@@standards.detail.obligation-may:Facultative`;
    return ob ? String(ob) : '—';
  }

  /** Ce que le verbe engage, au survol de l'étiquette. */
  obligationVerbHint(ob: string | undefined | null): string {
    if (ob === 'MUST') {
      return $localize`:@@standards.detail.obligation-must-hint:La norme dit « doit » : son manquement est une non-conformité.`;
    }
    if (ob === 'SHOULD') {
      return $localize`:@@standards.detail.obligation-should-hint:La norme dit « devrait » : son manquement n'est pas une non-conformité, mais une observation.`;
    }
    return $localize`:@@standards.detail.obligation-may-hint:La norme dit « peut » : la disposition est permise, jamais exigible.`;
  }

  /**
   * Le niveau de risque de l'exigence, dit pour ce qu'il est : un ordre de
   * passage dans le programme d'audit, pas une gravité de constat.
   *
   * <p>La ligne affichait « CRITICAL » en rouge, contre le texte d'une clause ISO
   * — et aucune norme ne publie cette échelle à quatre niveaux. Le client lisait
   * donc, sur une clause, un mot que son auditeur n'emploiera pas et un degré
   * qu'il ne retiendra pas : la gravité d'un constat se décide sur la preuve
   * trouvée (ISO/IEC 17021-1, 3.12 et 3.13), jamais d'avance sur la clause. Ce
   * qui reste légitime, et que l'étiquette dit maintenant, c'est l'approche par
   * les risques du programme d'audit (ISO 19011, 6.3) : par quoi commencer.
   */
  auditPriorityLabel(risk: string | undefined | null): string {
    if (risk === 'CRITICAL' || risk === 'HIGH') {
      return $localize`:@@standards.detail.audit-priority-high:À vérifier en premier`;
    }
    if (risk === 'MEDIUM') {
      return $localize`:@@standards.detail.audit-priority-medium:À vérifier`;
    }
    return $localize`:@@standards.detail.audit-priority-low:À vérifier en dernier`;
  }

  /** Pourquoi cette étiquette n'est pas une gravité, au survol. */
  get auditPriorityHint(): string {
    return $localize`:@@standards.detail.audit-priority-hint:Ordre de passage dans le programme d'audit (ISO 19011, 6.3). Ce n'est pas la gravité d'un constat : celle-ci se décide sur la preuve trouvée.`;
  }

  ncClass(type: string): string {
    return type === 'MAJOR' ? 'sev-crit' : type === 'MINOR' ? 'sev-maj' : 'sev-min';
  }

  scoreClass(score: number): string {
    return score >= 80 ? 'ok' : score >= 50 ? 'warn' : 'bad';
  }

  decisionClass(decision?: string): string {
    if (decision === 'CERTIFIABLE') return 'ok';
    if (decision === 'CERTIFIABLE_SOUS_RESERVE') return 'warn';
    return 'bad';
  }
}
