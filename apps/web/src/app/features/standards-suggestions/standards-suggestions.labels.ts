import { CatalogueLinkType, RefusalReason, SuggestionVerdict } from './standards-suggestions.types';

/** « iso-14001 » → « ISO 14001 » : le code du catalogue, écrit comme on le lit. */
export function standardLabel(code: string): string {
  const dash = code.indexOf('-');
  return dash < 0 ? code.toUpperCase() : `${code.slice(0, dash).toUpperCase()} ${code.slice(dash + 1).toUpperCase()}`;
}

/** « ISO 9001 §5.2 ». */
export function clauseLabel(standardCode: string, clauseCode: string): string {
  return `${standardLabel(standardCode)} §${clauseCode}`;
}

export function verdictLabel(verdict: SuggestionVerdict | null): string {
  switch (verdict) {
    case 'FITS': return $localize`:@@standards-suggestions.verdict.fits:Convient`;
    case 'PARTIAL': return $localize`:@@standards-suggestions.verdict.partial:Partiel`;
    default: return '';
  }
}

export function linkLabel(type: CatalogueLinkType): string {
  switch (type) {
    case 'EQUIVALENT': return $localize`:@@standards-suggestions.link.equivalent:Équivalente`;
    case 'COVERS': return $localize`:@@standards-suggestions.link.covers:Couvre`;
    default: return $localize`:@@standards-suggestions.link.related:Liée`;
  }
}

export const REFUSAL_REASONS: readonly RefusalReason[] = ['INSUFFICIENT_CONTENT', 'OUT_OF_SCOPE', 'OTHER'];

export function refusalLabel(reason: RefusalReason | null): string {
  switch (reason) {
    case 'INSUFFICIENT_CONTENT': return $localize`:@@standards-suggestions.refusal.insufficient:Contenu insuffisant`;
    case 'OUT_OF_SCOPE': return $localize`:@@standards-suggestions.refusal.out-of-scope:Hors périmètre`;
    case 'OTHER': return $localize`:@@standards-suggestions.refusal.other:Autre`;
    default: return '';
  }
}

/** « Version approuvée, signée » : le statut de la version lue, et sa signature. */
export function versionLabel(status: string | null, signed: boolean): string {
  let label: string;
  switch (status) {
    case 'PUBLISHED': label = $localize`:@@standards-suggestions.version.published:Version publiée`; break;
    case 'APPROVED': label = $localize`:@@standards-suggestions.version.approved:Version approuvée`; break;
    case 'IN_REVIEW': label = $localize`:@@standards-suggestions.version.in-review:Version en revue`; break;
    case 'OBSOLETE': label = $localize`:@@standards-suggestions.version.obsolete:Version obsolète`; break;
    default: label = $localize`:@@standards-suggestions.version.draft:Version brouillon`;
  }
  return signed ? label + $localize`:@@standards-suggestions.version.signed-suffix:, signée` : label;
}
