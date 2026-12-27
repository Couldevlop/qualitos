import { safeErrorMessage } from '../../core/http/error-message';

/** Nombre de documents qu'une étape peut porter (ADR 0179). */
export const MAX_STEP_EVIDENCES = 5;

/** Icône par famille de document : on reconnaît un PDF d'un tableur d'un coup d'œil. */
export function evidenceIcon(contentType: string): string {
  if (contentType === 'application/pdf') { return 'picture_as_pdf'; }
  if (contentType.startsWith('image/')) { return 'image'; }
  if (contentType.includes('spreadsheet')) { return 'table_chart'; }
  if (contentType.includes('wordprocessing')) { return 'description'; }
  return 'attach_file';
}

/** Le plafond atteint : cinq documents, 25 Mo sur le cycle, ou un cycle clos. */
export function evidenceLimitMessage(): string {
  return $localize`:@@pdca.evidence.limit:Dépôt refusé — 5 documents par étape et 25 Mo par cycle au maximum, sur un cycle en cours.`;
}

/**
 * Traduction des refus de téléversement. Chaque refus a sa raison : les
 * confondre reviendrait à dire « non » sans dire quoi corriger.
 */
export function evidenceRefusal(err: unknown): string {
  switch ((err as { status?: number } | null)?.status) {
    case 413: return $localize`:@@pdca.evidence.too-large:Pièce trop lourde — 10 Mo au maximum.`;
    case 400: return $localize`:@@pdca.evidence.rejected:Format refusé — PDF, image, Word ou Excel, et le contenu doit correspondre au format annoncé.`;
    case 409: return evidenceLimitMessage();
    case 404: return $localize`:@@pdca.evidence.gone:Cette étape n'existe plus — recharge la fiche.`;
    default: return safeErrorMessage(err, $localize`:@@pdca.evidence.error:Échec de l'ajout de la preuve.`);
  }
}

/**
 * 503 + ProblemDetail de type 'storage-disabled' → le stockage est coupé sur
 * cet environnement. Message dédié plutôt qu'une erreur brute qui ferait
 * croire à un bug.
 */
export function isStorageDisabled(err: unknown): boolean {
  const e = err as { status?: number; error?: { type?: unknown } } | null;
  const type = e?.error?.type;
  return e?.status === 503 && typeof type === 'string' && type.includes('storage-disabled');
}
