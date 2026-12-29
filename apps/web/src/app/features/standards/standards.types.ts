import { SpringPage } from '../pdca/pdca.types';

export type StandardStatus = 'PUBLISHED' | 'DEPRECATED' | 'WITHDRAWN';
export type AdoptionStatus = 'PLANNING' | 'IN_PROGRESS' | 'CERTIFIED' | 'SURVEILLANCE' | 'EXPIRED' | 'WITHDRAWN';
export type ObligationLevel = 'MUST' | 'SHOULD' | 'MAY';
export type RiskLevel = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
export type StageStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'DONE' | 'SKIPPED';

export interface StandardSummary {
  id: string;
  code: string;
  fullName: string;
  publisher?: string;
  currentVersion: string;
  family?: string;
  applicableIndustries?: string;
  status: StandardStatus;
  recertificationCycleMonths?: number;
  /**
   * Vrai si ce référentiel appartient au tenant (§8) : lui seul peut l'éditer ou
   * le supprimer. Le serveur expose un booléen et non l'identifiant du
   * propriétaire — la lecture étant déjà filtrée par tenant, il ne pourrait
   * désigner que nous.
   */
  owned: boolean;
  /** Vrai si le client a importé cette norme (ADR 0182), et non tirée d'une procédure. */
  imported: boolean;
}

/** L'aperçu d'un classeur d'import (ADR 0182) : ce qui serait enregistré, et ses défauts. */
export interface NormImportPreview {
  norm: ImportedNorm;
  clauses: number;
  requirements: number;
  mandatory: number;
  /** Les premiers défauts ; `issueCount` les compte tous. */
  issues: NormImportIssue[];
  issueCount: number;
  importable: boolean;
}
export interface ImportedNorm {
  code: string; name: string; version: string; publisher: string;
  sections: {
    code: string; title: string;
    clauses: { code: string; title: string; requirements: { code: string; text: string; obligation: ObligationLevel }[] }[];
  }[];
}
export type NormImportIssueCode =
  'SHEET_MISSING' | 'COLUMN_MISSING' | 'VALUE_REQUIRED' | 'VALUE_TOO_LONG' | 'VALUE_UNKNOWN' | 'CELL_IN_ERROR'
  | 'DUPLICATE_REQUIREMENT' | 'TITLE_MISMATCH' | 'NO_REQUIREMENT' | 'TOO_MANY_REQUIREMENTS' | 'TEXT_TOO_LARGE'
  | 'CODE_ALREADY_USED' | 'NUMERIC_CODE';
export interface NormImportIssue {
  severity: 'ERROR' | 'WARNING';
  code: NormImportIssueCode;
  sheet: string;
  /** Le numéro de ligne d'Excel, 0 si le défaut n'est pas sur une ligne. */
  line: number;
  column: string;
  value: string;
}
export interface NormImported { standardId: string; adoptionId: string; code: string; }

export interface RequirementDetail {
  id: string;
  code: string;
  text: string;
  obligation: ObligationLevel;
  evidenceTypes?: string;
  measurableCriteria?: string;
  riskIfMissing?: RiskLevel;
  orderIndex: number;
}
export interface ClauseDetail {
  id: string; code: string; title: string; description?: string;
  orderIndex: number; requirements: RequirementDetail[];
}
export interface SectionDetail {
  id: string; code: string; title: string; description?: string;
  orderIndex: number; clauses: ClauseDetail[];
}
/**
 * Saisie d'un nœud de l'arborescence d'un référentiel du tenant (§8).
 *
 * Les longueurs maximales sont celles des colonnes côté serveur — 20 pour un
 * code de section, 30 pour une clause et une exigence : les valider ici évite
 * un aller-retour pour une erreur que l'écran peut annoncer tout de suite.
 */
export interface SectionRequest {
  code: string;
  title: string;
  description?: string;
}
export interface ClauseRequest {
  code: string;
  title: string;
  description?: string;
}
export interface RequirementRequest {
  code: string;
  text: string;
  obligation: ObligationLevel;
  evidenceTypes?: string;
  measurableCriteria?: string;
  riskIfMissing?: RiskLevel;
}

export interface StandardDetail {
  id: string; code: string; fullName: string; publisher?: string;
  currentVersion: string; publicationDate?: string; family?: string;
  applicableIndustries?: string; description?: string;
  certificationBodyRequired: boolean; recertificationCycleMonths?: number;
  relatedNormCodes?: string; status: StandardStatus; sections: SectionDetail[];
  /** Voir {@link StandardSummary.owned}. */
  owned: boolean;
  /** Voir {@link StandardSummary.imported}. */
  imported: boolean;
  /** Faux si le texte de cette norme ne doit pas être envoyé à l'IA (ADR 0182). */
  aiTextAllowed: boolean;
}

export interface AdoptionResponse {
  id: string;
  tenantId: string;
  standardId: string;
  standardCode: string;
  standardName: string;
  status: AdoptionStatus;
  scopeDescription?: string;
  targetCertificationDate?: string;
  leadAuditorId?: string;
  certificationBody?: string;
  certifiedAt?: string;
  expiresAt?: string;
  createdAt: string;
  updatedAt: string;
}

export interface AdoptRequest {
  standardId: string;
  scopeDescription?: string;
  targetCertificationDate?: string;
  leadAuditorId?: string;
  certificationBody?: string;
}

export interface RoadmapStageResponse {
  id: string; stepNumber: number; name: string; description?: string;
  typicalDuration?: string; deliverables?: string; responsibleRole?: string;
  involvedModules?: string; status: StageStatus; assigneeId?: string;
  plannedStartDate?: string; plannedEndDate?: string;
  actualStartDate?: string; actualEndDate?: string; notes?: string; orderIndex: number;
}
export interface RoadmapSummary {
  tenantStandardId: string; totalStages: number; doneStages: number;
  inProgressStages: number; skippedStages: number; completionPercent: number;
  stages: RoadmapStageResponse[];
}
export interface UpdateStageRequest {
  status?: StageStatus; assigneeId?: string;
  plannedStartDate?: string; plannedEndDate?: string;
  actualStartDate?: string; actualEndDate?: string; notes?: string;
}

export interface ClauseAlignment {
  clauseId: string; clauseCode: string; clauseTitle: string;
  score: number; totalRequirements: number; coveredRequirements: number;
}
export interface SectionAlignment {
  sectionId: string; sectionCode: string; sectionTitle: string;
  score: number; totalRequirements: number; coveredRequirements: number;
  clauses: ClauseAlignment[];
}
export interface AlignmentReport {
  tenantStandardId: string; standardId: string; standardCode: string;
  overallScore: number; totalRequirements: number; coveredRequirements: number;
  totalMustRequirements: number; coveredMustRequirements: number;
  sections: SectionAlignment[];
}

export interface AuditFinding {
  requirementId: string; sectionCode: string; clauseCode: string;
  requirementCode: string; requirementText: string;
  obligation: ObligationLevel; riskIfMissing?: RiskLevel;
  findingSeverity: string; expectedEvidence?: string;
  remediationAction: string; remediationPriority: number;
}
export interface AuditBlancReport {
  tenantStandardId: string; standardId: string; standardCode: string;
  standardName: string; generatedAt: string; readinessScore: number;
  totalRequirements: number; coveredRequirements: number;
  mustTotal: number; mustCovered: number;
  /**
   * Les trois classes de l'ISO/IEC 17021-1. Une non-conformité MAJEURE met en
   * cause l'aptitude du système à atteindre ses résultats et bloque le
   * certificat jusqu'à sa levée ; une MINEURE est un manquement isolé, qui
   * demande un plan d'actions ; une OBSERVATION n'est pas une non-conformité.
   */
  majorGaps: number; minorGaps: number; observations: number;
  verdict: string; findings: AuditFinding[];
}

export interface DossierResponse {
  tenantStandardId: string; standardCode: string; standardName: string;
  generatedAt: string; sha256: string; anchorTxRef: string;
  fileName: string; contentType: string;
  readinessScore: number; roadmapCompletion: number;
  evidenceCount: number; htmlContent: string;
}

// ---- Storyboard IA (§7.4) ----
export interface StoryboardResponse {
  tenantStandardId: string;
  standardCode: string;
  narrative: string;
  provider: string;
  generatedAt: string;
}

// ---- Preuves (§8.4 onglet 6) ----
export type EvidenceType =
  | 'DOCUMENT' | 'AUDIT' | 'CAPA' | 'PDCA_CYCLE' | 'ISHIKAWA' | 'FIVES_AUDIT'
  | 'TRAINING_RECORD' | 'KPI_RECORD' | 'EXTERNAL_FILE' | 'OTHER';

export interface EvidenceResponse {
  id: string;
  tenantStandardId: string;
  requirementId: string;
  requirementCode: string;
  evidenceType: EvidenceType;
  evidenceRefId?: string;
  evidenceUri?: string;
  note?: string;
  linkedBy: string;
  linkedAt: string;
}

/** Un fichier déposé depuis l'espace d'une norme : entré dans la GED, lié comme preuve DOCUMENT. */
export interface UploadedEvidence {
  evidenceId: string;
  requirementId: string;
  requirementCode: string;
  documentId: string;
  documentCode: string;
  documentTitle: string;
  fileName: string;
  image: boolean;
}

export interface LinkEvidenceRequest {
  requirementId: string;
  evidenceType: EvidenceType;
  evidenceRefId?: string;
  evidenceUri?: string;
  note?: string;
  linkedBy: string;
}

// ---- Certification à blanc (§8.5 étapes 14-15 ; ISO/IEC 17021-1) ----
export type CertificationDecision =
  | 'CERTIFIABLE' | 'CERTIFIABLE_SOUS_RESERVE' | 'NON_CERTIFIABLE' | 'AJOURNE';

export interface AuditStageResult {
  stageNumber: number;
  name: string;
  passed: boolean;
  score: number;
  summary: string;
  watchPoints: string[];
}

export interface NonConformity {
  requirementId: string;
  sectionCode: string;
  clauseCode: string;
  requirementCode: string;
  requirementText: string;
  type: 'MAJOR' | 'MINOR' | 'OBSERVATION';
  description: string;
  requiredCorrection: string;
}

export interface MockCertificate {
  certificateNumber: string;
  standardCode: string;
  scope: string;
  certificationBody: string;
  issuedAt: string;
  expiresAt: string;
  conditions: string;
  disclaimer: string;
}

// ---- Bibliothèque documentaire (§8.4 onglet 3) ----
export type DocumentObligation = 'MANDATORY' | 'RECOMMENDED' | 'OPTIONAL';
export interface DocumentTemplate {
  id: string;
  code: string;
  name: string;
  obligation: DocumentObligation;
  category?: string;
  format?: string;
  mapsToClauses?: string;
  description?: string;
  downloadable: boolean;
}

// ---- Génération IA d'un brouillon de document (§8.8) ----
export interface AiDraftResponse {
  templateId: string;
  templateCode: string;
  templateName: string;
  draft: string;
  provider: string;
  latencyMs: number;
}

// ---- Cartographie des processus (§8.4 onglet 4) ----
export interface ProcessTemplate {
  id: string;
  code: string;
  name: string;
  description?: string;
  mapsToClauses?: string;
  bpmnUri?: string;
  orderIndex: number;
}

// ---- Veille normative (§8.4 onglet 8) ----
export type RevisionStatus = 'CURRENT' | 'PLANNED' | 'SUPERSEDED';
export interface StandardRevision {
  id: string;
  version: string;
  status: RevisionStatus;
  publishedDate?: string;
  effectiveDate?: string;
  summary?: string;
  impactNote?: string;
  sourceUrl?: string;
  orderIndex: number;
}

export interface CertificationBlancReport {
  tenantStandardId: string;
  standardId: string;
  standardCode: string;
  standardName: string;
  generatedAt: string;
  stage1: AuditStageResult;
  stage2: AuditStageResult;
  majorNonConformities: number;
  minorNonConformities: number;
  observations: number;
  decision: CertificationDecision;
  decisionLabel: string;
  nonConformities: NonConformity[];
  certificate?: MockCertificate;
  sha256: string;
  anchorTxRef: string;
  signature: string;
}

export type StandardsPage = SpringPage<StandardSummary>;
export type AdoptionsPage = SpringPage<AdoptionResponse>;
