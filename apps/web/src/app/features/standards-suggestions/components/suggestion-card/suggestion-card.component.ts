import { Component, EventEmitter, Input, OnChanges, Output, SimpleChanges } from '@angular/core';

import {
  REFUSAL_REASONS, clauseLabel, linkLabel, refusalLabel, verdictLabel, versionLabel
} from '../../standards-suggestions.labels';
import { EvidenceSuggestion, RefusalReason } from '../../standards-suggestions.types';

/** Les rôles qui décident : ceux que le serveur exige pour accepter ou refuser. */
export const DECIDE_ROLES = ['QUALITY_MANAGER', 'DIRECTOR_QUALITY', 'ADMIN_TENANT', 'SUPER_ADMIN'];

let nextId = 0;

/**
 * Le détail d'une suggestion de rattachement (ADR 0165) : clause visée, lien et
 * confiance, verdict, justification, passage cité, ce qui manque — et la décision.
 *
 * <p>La même carte sert l'écran « Suggestions de preuves » et l'espace d'une norme :
 * une personne y lit la même chose, où qu'elle décide. La carte ne décide rien
 * elle-même ; elle dit ce que la personne a choisi, l'écran qui la porte appelle le
 * serveur.
 */
@Component({
  selector: 'qos-suggestion-card',
  templateUrl: './suggestion-card.component.html',
  styleUrls: ['./suggestion-card.component.scss'],
  standalone: false
})
export class SuggestionCardComponent implements OnChanges {

  @Input() suggestion: EvidenceSuggestion | null = null;
  @Input() canDecide = false;
  @Input() busy = false;

  @Output() readonly accepted = new EventEmitter<EvidenceSuggestion>();
  @Output() readonly acceptedAsPartial = new EventEmitter<EvidenceSuggestion>();
  @Output() readonly refused = new EventEmitter<RefusalReason>();

  readonly reasons = REFUSAL_REASONS;
  readonly titleId = `qos-suggestion-title-${nextId}`;
  readonly motifId = `qos-suggestion-motif-${nextId++}`;
  refusalReason: RefusalReason | '' = '';

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['suggestion']) {
      this.refusalReason = '';
    }
  }

  refuse(): void {
    if (this.refusalReason) {
      this.refused.emit(this.refusalReason);
    }
  }

  clause(standardCode: string, clauseCode: string): string { return clauseLabel(standardCode, clauseCode); }
  verdict(s: EvidenceSuggestion): string { return verdictLabel(s.verdict); }
  link(s: EvidenceSuggestion): string { return linkLabel(s.linkType); }
  version(s: EvidenceSuggestion): string { return versionLabel(s.documentVersionStatus, s.documentSigned); }
  refusal(reason: RefusalReason | null): string { return refusalLabel(reason); }
}
