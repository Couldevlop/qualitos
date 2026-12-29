import { Component, EventEmitter, Input, OnChanges, OnDestroy, Output, SimpleChanges } from '@angular/core';
import { Subscription } from 'rxjs';

import { StandardsSuggestionsService } from '../../../standards-suggestions/standards-suggestions.service';
import { RequirementProposal } from '../../../standards-suggestions/standards-suggestions.types';

/**
 * Les exigences de la norme ouverte les plus proches de la pièce choisie (ADR 0181).
 *
 * La recherche part dès qu'une pièce est choisie et qu'aucune exigence ne l'est encore.
 * Elle n'enregistre rien et ne présélectionne rien : la personne choisit.
 */
@Component({
  selector: 'qos-requirement-proposals',
  templateUrl: './requirement-proposals.component.html',
  styleUrls: ['./requirement-proposals.component.scss'],
  standalone: false
})
export class RequirementProposalsComponent implements OnChanges, OnDestroy {

  @Input() adoptionId = '';
  @Input() documentId = '';
  @Input() file: File | null = null;
  /** L'exigence retenue dans le formulaire : déjà choisie, il n'y a rien à proposer. */
  @Input() requirementId = '';
  @Output() readonly picked = new EventEmitter<string>();

  loading = false;
  failed = false;
  proposal: RequirementProposal | null = null;
  private request?: Subscription;

  constructor(private readonly suggestions: StandardsSuggestionsService) {}

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['documentId'] || changes['file']) {
      this.search();
    }
  }

  ngOnDestroy(): void {
    this.request?.unsubscribe();
  }

  private search(): void {
    this.request?.unsubscribe();
    this.loading = false;
    this.failed = false;
    this.proposal = null;
    if (this.requirementId || (!this.file && !this.documentId)) {
      return;
    }
    this.loading = true;
    const call = this.file
      ? this.suggestions.proposeForFile(this.adoptionId, this.file)
      : this.suggestions.proposeForDocument(this.adoptionId, this.documentId);
    this.request = call.subscribe({
      next: p => {
        this.loading = false;
        this.proposal = p;
      },
      error: e => {
        console.warn('[requirement-proposals] search failed', e?.status);
        this.loading = false;
        this.failed = true;
      }
    });
  }
}
