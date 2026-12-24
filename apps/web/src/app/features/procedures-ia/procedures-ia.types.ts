/**
 * Contrat d'échange de la génération de procédures par l'IA (Analyses IA ›
 * Nouveau processus).
 *
 * <p>Les listes fermées (catégories, fonctions, secteurs, référentiels…) viennent
 * du serveur : il est seul à les valider, et la recherche web n'est construite
 * qu'à partir de leurs CODES. L'écran n'en tient donc aucune copie.
 */

export type ProcedureStatus = 'BROUILLON' | 'MODIF' | 'VALIDE' | 'SIGNATURE' | 'APPROUVE';
export type ProcedureMode = 'AI' | 'LOCAL';
export type SectionType = 'text' | 'list' | 'table' | 'steps' | 'turtle' | 'org' | 'hist' | 'sig';
export type SignatoryStatus = 'DRAFT' | 'REQUESTED' | 'SIGNED';
export type SourceKind = 'GED' | 'NORME' | 'WEB';
export type ExportFormat = 'pdf' | 'docx';

export interface CodeLabel {
  code: string;
  label: string;
}

export interface CategoryOption extends CodeLabel {
  type: string;
  prefix: string;
  subcategories: CodeLabel[];
}

export interface DetailOption extends CodeLabel {
  /** Nombre d'étapes attendu, tel que le serveur le libelle (« 8 à 10 étapes »). */
  steps: string | number;
}

export interface ProcedureOptions {
  categories: CategoryOption[];
  pilotFunctions: CodeLabel[];
  signatoryFunctions: CodeLabel[];
  sectors: CodeLabel[];
  referentials: CodeLabel[];
  types: CodeLabel[];
  details: DetailOption[];
  additionalSections: CodeLabel[];
}

export interface ProcedureSummary {
  id: string;
  code: string;
  titre: string;
  version: string;
  status: ProcedureStatus;
  updatedAt: string;
}

export interface ProcedureStep {
  activite: string;
  responsable: string;
  type: 'action' | 'decision';
  non: number;
  description: string;
  entree: string;
  sortie: string;
  enregistrement: string;
}

export interface ProcedureSection {
  id: string;
  titre: string;
  type: SectionType;
  paras?: string[];
  items?: string[];
  cols?: string[];
  rows?: string[][];
  declencheur?: string;
  steps?: ProcedureStep[];
  entrees?: string[];
  sorties?: string[];
  ressources?: string[];
  methodes?: string[];
  competences?: string[];
}

export interface ProcedureSource {
  kind: SourceKind;
  title: string;
  reference: string;
  excerpt: string;
}

export interface ProcedureRevision {
  version: string;
  date: string;
  nature: string;
  auteur: string;
}

export interface ProcedureSignatory {
  id: string;
  accountId: string | null;
  displayName: string | null;
  email: string | null;
  function: CodeLabel;
  pilot: boolean;
  required: boolean;
  status: SignatoryStatus;
  signedAt: string | null;
  hash: string | null;
}

export interface ProcedureJournalEntry {
  at: string;
  actorName: string;
  message: string;
}

export interface ProcedurePerson {
  accountId: string | null;
  displayName: string | null;
  email: string | null;
}

export interface ProcedureCriteria {
  redacteur: ProcedurePerson | null;
  pilotFunction: CodeLabel;
  category: CodeLabel;
  subcategory: CodeLabel;
  type: CodeLabel;
  detail: CodeLabel;
  sector: CodeLabel;
  referentials: CodeLabel[];
  context: string | null;
  /** Langue de rédaction : `fr`, `en`, `es` ou `de`. */
  language: string;
}

export interface ProcedureView {
  id: string;
  code: string;
  titre: string;
  organisation: string;
  dateApplication: string;
  version: string;
  status: ProcedureStatus;
  mode: ProcedureMode;
  contentHash: string;
  criteria: ProcedureCriteria;
  sections: ProcedureSection[];
  notes: string[];
  sources: ProcedureSource[];
  revisions: ProcedureRevision[];
  signatories: ProcedureSignatory[];
  journal: ProcedureJournalEntry[];
  gedDocumentId: string | null;
  gedDocumentCode: string | null;
  /** Verrou optimiste : renvoyé tel quel avec la modification suivante du contenu. */
  lockVersion: number;
}

/** L'état d'une rédaction par l'IA, menée en arrière-plan par le serveur. */
export type GenerationStatus = 'EN_COURS' | 'TERMINEE' | 'ECHEC';

/** Le refus d'une rédaction en échec, tel que l'appel direct l'aurait rendu. */
export interface GenerationError {
  type: string;
  status: number;
  detail: string;
}

/** Une rédaction par l'IA : la procédure créée quand elle aboutit, son refus quand elle échoue. */
export interface GenerationJob {
  id: string;
  status: GenerationStatus;
  procedureId?: string;
  error?: GenerationError;
  startedAt?: string;
  /** Échéance de la tâche : passée, le serveur la lit en échec. */
  deadlineAt?: string;
  finishedAt?: string;
}

export interface GenerateProcedureRequest {
  organisation: string;
  redacteurAccountId: string | null;
  pilotFunction: string;
  category: string;
  subcategory: string;
  type: string;
  detail: string;
  sector: string;
  language: string;
  referentials: string[];
  context: string;
  mode: ProcedureMode;
}

export interface ProcedureContentUpdate {
  titre: string;
  organisation: string;
  code: string;
  dateApplication: string;
  sections: ProcedureSection[];
  motif: string;
  /** La version lue : une copie périmée reçoit 409 et l'écran recharge. */
  lockVersion: number;
}

export interface AddSectionRequest {
  optionCode: string | null;
  name: string;
  description: string | null;
  useAi: boolean;
}

export interface SignatoryInput {
  id: string | null;
  accountId: string | null;
  functionCode: string;
  required: boolean;
}

export interface SignRequest {
  typedName: string;
  certified: true;
  contentHash: string;
}

/** Processus documentaire de la GED (`GET /api/v1/documents/processes`). */
export interface DocumentProcess {
  id: string;
  name: string;
  position: number;
}
