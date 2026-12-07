import { SpringPage } from '../pdca/pdca.types';
import { NcCategory } from '../nc/nc.types';

export type SupplierStatus =
  | 'PROSPECT' | 'APPROVED' | 'CONDITIONAL' | 'SUSPENDED' | 'BLACKLISTED';

export type SupplierType =
  | 'RAW_MATERIAL' | 'COMPONENT' | 'SERVICE'
  | 'CONTRACT_MANUFACTURER' | 'SOFTWARE' | 'LOGISTICS' | 'OTHER';

export type NonConformitySeverity = 'MINOR' | 'MAJOR' | 'CRITICAL';
export type NonConformityStatus   = 'OPEN' | 'IN_REVIEW' | 'RESOLVED' | 'REJECTED';

export interface SupplierResponse {
  id: string;
  tenantId: string;
  code: string;
  name: string;
  countryCode?: string;
  contactEmail?: string;
  supplierType: SupplierType;
  status: SupplierStatus;
  score: number;                 // 0-100
  lastAuditAt?: string;
  approvedAt?: string;
  approvedBy?: string;
  createdBy: string;
  createdAt: string;
  updatedAt: string;
}

export type SupplierPage = SpringPage<SupplierResponse>;

export interface CreateSupplierRequest {
  code: string;
  name: string;
  countryCode?: string;
  contactEmail?: string;
  supplierType: SupplierType;
  createdBy: string;
}

export interface UpdateSupplierRequest {
  name?: string;
  countryCode?: string;
  contactEmail?: string;
  supplierType?: SupplierType;
}

export interface StatusChangeRequest {
  actorUserId: string;
  reason?: string;
}

export interface AuditResponse {
  id: string;
  tenantId: string;
  supplierId: string;
  auditedOn: string;
  score: number;
  auditorUserId?: string;
  findingsSummary?: string;
  criticalFindingsCount: number;
  majorFindingsCount: number;
  minorFindingsCount: number;
  createdAt: string;
}

export type AuditPage = SpringPage<AuditResponse>;

export interface CreateAuditRequest {
  auditedOn: string;
  score: number;
  auditorUserId?: string;
  findingsSummary?: string;
  criticalFindingsCount?: number;
  majorFindingsCount?: number;
  minorFindingsCount?: number;
}

export interface NonConformityResponse {
  id: string;
  tenantId: string;
  supplierId: string;
  /** Le fournisseur de la NC — renseigné pour la liste transverse des NC. */
  supplierCode?: string;
  supplierName?: string;
  /**
   * Référence de l'écart, « Sup-NC-2026-0007 ». Absente des écarts saisis avant
   * qu'elle existe : l'écran affiche alors « — » plutôt qu'un numéro inventé.
   */
  reference?: string;
  lotReference?: string;
  description?: string;
  severity: NonConformitySeverity;
  status: NonConformityStatus;
  detectedOn: string;
  resolvedOn?: string;
  resolution?: string;
  /** Référence de la pièce touchée ; absente des NC saisies avant qu'elle soit exigée. */
  partNumber?: string;
  partQuantity?: number;
  /**
   * Le CLASSEMENT de l'écart : sa famille et la nature du constat.
   *
   * <p>Absents des écarts saisis avant qu'ils existent, et personne ne peut les
   * classer à leur place. Un écart non classé ne se voit proposer aucune
   * récidive -- le classement est la question, pas une case à remplir de force.
   */
  category?: NcCategory;
  natureCode?: string;
  eightDRequested: boolean;
  eightDReceived: boolean;
  documentCount: number;
  createdAt: string;
  updatedAt: string;
}

export type NonConformityPage = SpringPage<NonConformityResponse>;

export interface CreateNonConformityRequest {
  /** Ouverte par défaut ; une NC se saisit aussi déjà clôturée ou annulée. */
  status?: NonConformityStatus;
  lotReference?: string;
  description?: string;
  severity: NonConformitySeverity;
  detectedOn: string;
  partNumber: string;
  partQuantity: number;
  /** La famille de l'écart, dans le même catalogue que les écarts internes. */
  category?: NcCategory;
  /** La nature du constat, par son code de catalogue. */
  natureCode?: string;
  /**
   * Les écarts antérieurs DE CE FOURNISSEUR que le lecteur reconnaît comme le
   * même problème.
   *
   * <p>Le fournisseur fait partie de la question : deux fournisseurs peuvent
   * livrer la même pièce avec le même défaut sans que ce soit le même problème
   * -- ce sont deux problèmes, chez deux entreprises.
   */
  recurrenceOfNcIds?: string[];
  eightDRequested?: boolean;
  eightDReceived?: boolean;
}

export interface UpdateNonConformityRequest {
  lotReference?: string;
  description?: string;
  severity?: NonConformitySeverity;
  status?: NonConformityStatus;
  resolvedOn?: string;
  resolution?: string;
  partNumber?: string;
  partQuantity?: number;
  category?: NcCategory;
  /** Chaîne vide = effacer le classement fin ; absent = inchangé. */
  natureCode?: string;
  eightDRequested?: boolean;
  eightDReceived?: boolean;
}

/** Filtres de la liste transverse des NC fournisseur. */
export interface NonConformityFilters {
  supplierId?: string;
  status?: NonConformityStatus;
  severity?: NonConformitySeverity;
}

export interface CertificateResponse {
  id: string;
  tenantId: string;
  supplierId: string;
  standardCode: string;
  reference?: string;
  issuedOn: string;
  expiresOn: string;
  documentUrl?: string;
  expired: boolean;
  documentCount: number;
  createdAt: string;
  updatedAt: string;
}

export type CertificatePage = SpringPage<CertificateResponse>;

export interface CreateCertificateRequest {
  standardCode: string;
  reference?: string;
  issuedOn: string;
  expiresOn: string;
  documentUrl?: string;
}

export interface SupplierStatistics {
  supplierId: string;
  score: number;
  status: SupplierStatus;
  openNonConformities: number;
  resolvedNonConformitiesRecent: number;
  expiredCertificates: number;
  lastAuditAt?: string;
}

/** Ce qui porte un document fournisseur. */
export type SupplierDocumentOwnerType = 'NON_CONFORMITY' | 'CERTIFICATE';

/** Nature d'un document : elle se lit dans la fiche NC imprimée et dans la GED. */
export type SupplierDocumentCategory = 'EIGHT_D' | 'CAPA_EVIDENCE' | 'CERTIFICATE' | 'OTHER';

export interface SupplierDocument {
  id: string;
  supplierId: string;
  ownerType: SupplierDocumentOwnerType;
  ownerId: string;
  category: SupplierDocumentCategory;
  contentType: string;
  sizeBytes: number;
  originalFilename?: string;
  uploadedBy?: string;
  createdAt: string;
  /** Lien de lecture présigné, de courte durée ; absent de la réponse de dépôt. */
  url?: string;
}

/** Ligne de la vue « Documents fournisseurs » de la GED. */
export interface SupplierDocumentCatalogItem extends SupplierDocument {
  supplierCode?: string;
  supplierName?: string;
  /** Référence de pièce de la NC, ou norme et référence du certificat. */
  ownerLabel?: string;
}

export type SupplierDocumentCatalogPage = SpringPage<SupplierDocumentCatalogItem>;

export interface SupplierDocumentFilters {
  supplierId?: string;
  ownerType?: SupplierDocumentOwnerType;
  category?: SupplierDocumentCategory;
  q?: string;
}

/**
 * Ce qu'une extraction d'écarts fournisseurs demande au serveur.
 *
 * <p>LES LIBELLÉS VOYAGENT AVEC LA DEMANDE : le serveur n'a aucune chaîne de
 * traduction, et l'application se lit en six langues. Ce qu'on envoie ici est
 * exactement ce qu'on relira dans le fichier ; un libellé omis en sort sous son
 * code, pour que l'oubli se voie.
 */
export interface SupplierNcExportRequest {
  /** Les colonnes cochées, par leur code. Le serveur refuse tout code inconnu. */
  columns: string[];
  /** L'en-tête de chaque colonne, par son code. */
  headers: Record<string, string>;
  /** Le libellé des valeurs codées (statut, gravité, oui/non). */
  values: Record<string, string>;
  /** Le nom de l'onglet, tel qu'il se lira dans le tableur. */
  sheetName: string;
  /** Le nom proposé au téléchargement. */
  fileName: string;
}

/**
 * Un écart fournisseur antérieur proposé au lecteur, à cocher s'il le
 * reconnaît. Le descriptif accompagne la référence : c'est lui qui permet de
 * reconnaître sans ouvrir la fiche.
 */
export interface SimilarSupplierNcRow {
  id: string;
  reference: string;
  description: string;
  severity?: NonConformitySeverity | string;
  status?: NonConformityStatus | string;
  detectedOn?: string;
}
