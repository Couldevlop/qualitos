/**
 * La fin de contrat d'un client, telle que api-core la rend (ADR 0163).
 *
 * Deux temps : l'export complet (une archive ZIP signée), puis, au plus tôt
 * trente jours après, l'effacement certifié de toutes les données du client.
 */
export type OffboardingStatus = 'EXPORTING' | 'EXPORT_FAILED' | 'EXPORT_READY' | 'PURGING' | 'PURGED';

/** Les quatre parts de l'effacement, une par service qui détient des données du client. */
export type OffboardingStepName = 'QUALITY_ENGINE' | 'IOT_HUB' | 'IDENTITY' | 'CORE';

export interface OffboardingArchive {
  sha256: string;
  sizeBytes: number;
  fileCount: number;
  manifestSha256: string;
}

export interface OffboardingStep {
  step: OffboardingStepName;
  done: boolean;
  completedAt: string | null;
  rows: number;
  items: number;
}

export interface OffboardingView {
  tenantId: string;
  tenantName: string;
  status: OffboardingStatus;
  exportRequestedAt: string;
  exportedAt: string | null;
  purgeNotBefore: string | null;
  failureReason: string | null;
  archive: OffboardingArchive | null;
  purgeStartedAt: string | null;
  purgedAt: string | null;
  steps: OffboardingStep[];
  certificateSha256: string | null;
  certificateAvailable: boolean;
}

/** Un lien de téléchargement de l'archive, de courte durée. */
export interface OffboardingExportLink {
  url: string;
  expiresAt: string;
}

/** Les types de refus que le serveur nomme (RFC 7807), pour les distinguer à l'écran. */
export const OFFBOARDING_ERRORS = {
  stepUpRequired: 'https://qualitos.io/errors/step-up-required',
  tooEarly: 'https://qualitos.io/errors/offboarding-too-early',
  nameMismatch: 'https://qualitos.io/errors/offboarding-name-mismatch',
  state: 'https://qualitos.io/errors/offboarding-state'
} as const;
