import { Component, EventEmitter, Input, OnChanges, OnDestroy, Output } from '@angular/core';
import { Subscription, from } from 'rxjs';
import { concatMap } from 'rxjs/operators';

import { StandardsSuggestionsService } from '../../../standards-suggestions/standards-suggestions.service';
import { SharedClause } from '../../../standards-suggestions/standards-suggestions.types';

/** Le nombre de normes que le serveur compare en un appel. */
const BATCH = 5;

/**
 * Les autres normes adoptées qui partagent la clause retenue (ADR 0183) : les équivalences du
 * catalogue d'abord, puis celles que l'IA rapproche par le texte, à vérifier.
 *
 * Rien n'est coché d'avance : la personne choisit les normes que sa pièce doit aussi prouver.
 */
@Component({
  selector: 'qos-shared-standards',
  templateUrl: './shared-standards.component.html',
  styleUrls: ['./shared-standards.component.scss'],
  standalone: false
})
export class SharedStandardsComponent implements OnChanges, OnDestroy {

  @Input() adoptionId = '';
  /** L'exigence retenue ; vide tant qu'il n'y a pas d'exigence et de pièce à partager. */
  @Input() requirementId = '';
  @Output() readonly picksChange = new EventEmitter<SharedClause[]>();

  shared: SharedClause[] = [];
  loading = false;
  failed = false;
  private readonly picked = new Set<SharedClause>();
  private request?: Subscription;

  constructor(private readonly suggestions: StandardsSuggestionsService) {}

  ngOnChanges(): void {
    this.request?.unsubscribe();
    this.shared = [];
    this.loading = false;
    this.failed = false;
    this.picked.clear();
    this.picksChange.emit([]);
    if (this.requirementId) {
      this.search();
    }
  }

  ngOnDestroy(): void {
    this.request?.unsubscribe();
  }

  isPicked(clause: SharedClause): boolean {
    return this.picked.has(clause);
  }

  toggle(clause: SharedClause): void {
    if (!this.picked.delete(clause)) {
      this.picked.add(clause);
    }
    this.picksChange.emit(this.shared.filter(s => this.picked.has(s)));
  }

  private search(): void {
    this.loading = true;
    this.request = this.suggestions.sharedClauses(this.adoptionId, this.requirementId).pipe(
      concatMap(found => {
        this.shared = found.shared;
        const batches: string[][] = [];
        for (let i = 0; i < found.toCompare.length; i += BATCH) {
          batches.push(found.toCompare.slice(i, i + BATCH));
        }
        return from(batches);
      }),
      concatMap(batch => this.suggestions.compareClauses(this.adoptionId, this.requirementId, batch))
    ).subscribe({
      next: close => this.shared = [...this.shared, ...close],
      error: e => {
        console.warn('[shared-standards] search failed', e?.status);
        this.loading = false;
        this.failed = true;
      },
      complete: () => this.loading = false
    });
  }
}
