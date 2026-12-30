/** Contrat de `/api/v1/standards/evidence-suggestions` (ADR 0165). */

export type SuggestionStatus = 'PENDING' | 'ACCEPTED' | 'ACCEPTED_PARTIAL' | 'REFUSED' | 'NOT_PROPOSED';
export type SuggestionVerdict = 'FITS' | 'PARTIAL';
export type CatalogueLinkType = 'EQUIVALENT' | 'COVERS' | 'RELATED';
export type RefusalReason = 'INSUFFICIENT_CONTENT' | 'OUT_OF_SCOPE' | 'OTHER';
export type AnalysisOutcome =
  'PROPOSED' | 'NOTHING_TO_PROPOSE' | 'NO_CANDIDATE' | 'NOT_A_DOCUMENT' | 'DOCUMENT_UNREADABLE';

export interface EvidenceSuggestion {
  id: string;
  status: SuggestionStatus;
  sourceEvidenceId: string;
  documentId: string;
  documentTitle: string;
  documentVersionId: string;
  documentVersionNumber: number;
  documentVersionStatus: string | null;
  documentSigned: boolean;
  sourceStandardCode: string;
  sourceClauseCode: string;
  targetStandardCode: string;
  targetClauseCode: string;
  linkType: CatalogueLinkType;
  /** Indice de confiance du lien au catalogue ; nul pour une suggestion antérieure. */
  linkConfidence: number | null;
  verdict: SuggestionVerdict | null;
  confidence: number | null;
  justification: string | null;
  passage: string | null;
  passagePage: number | null;
  missing: string[];
  textTruncated: boolean;
  createdAt: string;
  decidedAt: string | null;
  refusalReason: RefusalReason | null;
}

export interface SuggestionOverview {
  pending: EvidenceSuggestion[];
  validated: EvidenceSuggestion[];
  refused: EvidenceSuggestion[];
  tooWeak: EvidenceSuggestion[];
  counters: { pending: number; pendingFits: number; pendingPartial: number };
  compliance: { provenPercent: number | null; pendingPoints: number };
  targetStandards: string[];
}

/** Une exigence de la norme ouverte, proposée au dépôt d'une preuve (ADR 0181). */
export interface ProposedRequirement {
  id: string;
  code: string;
  clauseTitle: string;
  text: string;
}

/** Les exigences les plus proches d'un document, dans l'ordre : une ressemblance, pas un verdict. */
export interface RequirementProposal {
  outcome: 'PROPOSED' | 'DOCUMENT_UNREADABLE' | 'AI_NOT_ALLOWED';
  documentTitle: string;
  requirements: ProposedRequirement[];
  /** Celles dont le document cite la clause : elles viennent en premier. */
  citedIds: string[];
}

/** Une clause d'une autre norme adoptée qui partage le sujet de celle retenue (ADR 0183). */
export interface SharedClause {
  adoptionId: string;
  standardCode: string;
  standardName: string;
  clauseCode: string;
  clauseTitle: string;
  /** Établie par le catalogue, ou rapprochée par l'IA et à vérifier. */
  origin: 'CATALOGUE' | 'CLOSE_BY_AI';
  requirements: ProposedRequirement[];
}

export interface SharedClauses {
  shared: SharedClause[];
  /** Les adoptions que l'IA n'a pas encore comparées. */
  toCompare: string[];
}

export type AnalysisStatus = 'RUNNING' | 'DONE' | 'FAILED';
export type AnalysisFailure = 'ERROR' | 'SATURATED' | 'TENANT_BUSY' | 'EXPIRED';

/** Une analyse en arrière-plan (ADR 0171) : lancée tout de suite, lue jusqu'à son terme. */
export interface AnalysisView {
  id: string;
  adoptionId: string;
  evidenceId: string;
  status: AnalysisStatus;
  outcome: AnalysisOutcome | null;
  proposed: number;
  tooWeak: number;
  failure: AnalysisFailure | null;
  startedAt: string;
  finishedAt: string | null;
}

/**
 * La conformité d'UNE norme adoptée : le prouvé, et à part ce que les suggestions
 * en attente qui la visent pourraient y ajouter. Le prouvé ne compte jamais une
 * suggestion en attente.
 */
export interface AdoptionCompliance {
  adoptionId: string;
  standardCode: string;
  provenPercent: number | null;
  pendingPoints: number;
  pendingSuggestions: number;
}

/** L'espace d'une norme : les suggestions nées de ses preuves, et sa conformité. */
export interface AdoptionSuggestions {
  pending: EvidenceSuggestion[];
  compliance: AdoptionCompliance | null;
}
