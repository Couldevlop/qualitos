/** L'édition de l'installation et l'état de sa licence (ADR 0082), tels que `/api/v1/edition` les rend. */

export type Edition = 'SAAS' | 'ONPREM';

export type LicenseStatus =
  'VALID' | 'GRACE' | 'EXPIRED' | 'NOT_YET_VALID' | 'INVALID' | 'MISSING' | 'NOT_REQUIRED';

export interface EditionView {
  edition: Edition;
  licenseStatus: LicenseStatus;
  /** Faux : l'installation est en lecture seule. */
  writable: boolean;
  /** Pourquoi la licence n'est pas utilisable, à montrer à l'administrateur. */
  reason: string | null;
  customer: string | null;
  licenseId: string | null;
  tier: string | null;
  modules: string[];
  /** Plafond de CONTRIBUTEURS (ADR 0162), nom gardé pour les licences signées ; 0 = sans limite. */
  maxUsers: number | null;
  /** Tous les membres actifs, lecteurs compris : ce n'est pas ce que compare le plafond. */
  activeUsers: number | null;
  expiresAt: string | null;
  graceEndsAt: string | null;
  /** Jours avant l'échéance ; négatif une fois passée. */
  daysLeft: number | null;
  /** Places prises, comparées à `maxUsers` : membres contributeurs + consultants. */
  contributors: number | null;
  /** Membres actifs qui portent un rôle d'écriture. */
  contributorMembers: number | null;
  /** Consultants de cabinets partenaires sous accord d'intervention en vigueur. */
  contributorConsultants: number | null;
  /** Membres actifs en lecture seule : illimités, non décomptés. */
  readers: number | null;
}

/** L'édition historique : la plateforme de l'éditeur. */
export const SAAS: EditionView = {
  edition: 'SAAS', licenseStatus: 'NOT_REQUIRED', writable: true, reason: null, customer: null, licenseId: null,
  tier: null, modules: [], maxUsers: null, activeUsers: null, expiresAt: null, graceEndsAt: null, daysLeft: null,
  contributors: null, contributorMembers: null, contributorConsultants: null, readers: null
};

/** On prévient l'administrateur un mois avant l'échéance. */
export const WARN_DAYS = 30;
