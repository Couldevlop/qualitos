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

export interface AnalysisResult {
  outcome: AnalysisOutcome;
  proposed: number;
  tooWeak: number;
}
