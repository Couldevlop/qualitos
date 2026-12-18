import { Component, OnDestroy, OnInit } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Subscription } from 'rxjs';

import { AuthService } from '../../../../core/auth/auth.service';
import {
  REFUSAL_REASONS, clauseLabel, linkLabel, refusalLabel, standardLabel, verdictLabel, versionLabel
} from '../../standards-suggestions.labels';
import { StandardsSuggestionsService } from '../../standards-suggestions.service';
import { EvidenceSuggestion, RefusalReason, SuggestionOverview } from '../../standards-suggestions.types';

/** Les rôles qui décident : ceux que le serveur exige pour accepter ou refuser. */
const DECIDE_ROLES = ['QUALITY_MANAGER', 'DIRECTOR_QUALITY', 'ADMIN_TENANT', 'SUPER_ADMIN'];

export type SuggestionTab = 'pending' | 'validated' | 'refused';

/**
 * « Suggestions de rattachement de preuves » : l'IA propose de compter une
 * preuve déjà déposée pour la clause équivalente d'une autre norme ; une
 * personne accepte, accepte comme partielle ou refuse. Rien n'entre dans le
 * calcul de conformité avant cette décision.
 */
@Component({
  selector: 'qos-suggestions-page',
  templateUrl: './suggestions-page.component.html',
  styleUrls: ['./suggestions-page.component.scss'],
  standalone: false
})
export class SuggestionsPageComponent implements OnInit, OnDestroy {

  readonly breadcrumbs = [
    { label: $localize`:@@nav.operations:Opérations` },
    { label: $localize`:@@nav.standards-hub:Standards Hub`, route: '/standards' },
    { label: $localize`:@@standards-suggestions.crumb:Suggestions de preuves` }
  ];

  readonly reasons = REFUSAL_REASONS;
  readonly canDecide: boolean;

  overview: SuggestionOverview | null = null;
  loading = true;
  failed = false;
  busy = false;
  tab: SuggestionTab = 'pending';
  targetStandard = '';
  selected: EvidenceSuggestion | null = null;
  refusalReason: RefusalReason | '' = '';

  private sub?: Subscription;

  constructor(private readonly svc: StandardsSuggestionsService,
              private readonly snack: MatSnackBar,
              auth: AuthService) {
    this.canDecide = auth.hasAnyRole(DECIDE_ROLES);
  }

  ngOnInit(): void {
    this.load();
  }

  ngOnDestroy(): void {
    this.sub?.unsubscribe();
  }

  load(): void {
    this.sub?.unsubscribe();
    this.loading = true;
    this.failed = false;
    this.sub = this.svc.overview(this.targetStandard || null).subscribe({
      next: o => {
        this.overview = o;
        this.loading = false;
        this.keepSelection();
      },
      error: () => {
        this.loading = false;
        this.failed = true;
      }
    });
  }

  get rows(): EvidenceSuggestion[] {
    if (!this.overview) {
      return [];
    }
    return this.tab === 'pending' ? this.overview.pending
      : this.tab === 'validated' ? this.overview.validated : this.overview.refused;
  }

  /** « Registre des risques → ISO 45001 §6.1 », un par lien trop faible. */
  get tooWeakText(): string {
    return (this.overview?.tooWeak ?? [])
      .map(s => `${s.documentTitle} → ${clauseLabel(s.targetStandardCode, s.targetClauseCode)}`)
      .join(' ; ');
  }

  showTab(tab: SuggestionTab): void {
    this.tab = tab;
    this.selected = this.rows[0] ?? null;
    this.refusalReason = '';
  }

  select(s: EvidenceSuggestion): void {
    this.selected = s;
    this.refusalReason = '';
  }

  accept(): void {
    this.decide(s => this.svc.accept(s.id),
      $localize`:@@standards-suggestions.done.accepted:Suggestion acceptée : la preuve est rattachée.`);
  }

  acceptAsPartial(): void {
    this.decide(s => this.svc.acceptAsPartial(s.id),
      $localize`:@@standards-suggestions.done.partial:Suggestion acceptée comme partielle.`);
  }

  refuse(): void {
    const reason = this.refusalReason;
    if (!reason) {
      return;
    }
    this.decide(s => this.svc.refuse(s.id, reason),
      $localize`:@@standards-suggestions.done.refused:Suggestion refusée.`);
  }

  private decide(call: (s: EvidenceSuggestion) => ReturnType<StandardsSuggestionsService['accept']>,
                 done: string): void {
    const s = this.selected;
    if (!s || this.busy) {
      return;
    }
    this.busy = true;
    call(s).subscribe({
      next: () => {
        this.busy = false;
        this.selected = null;
        this.snack.open(done, $localize`:@@common.ok:OK`, { duration: 3000 });
        this.load();
      },
      error: err => {
        this.busy = false;
        const msg = err?.status === 409 && err?.error?.detail
          ? err.error.detail
          : $localize`:@@standards-suggestions.error.decide:La décision n'a pas pu être enregistrée.`;
        this.snack.open(msg, $localize`:@@common.close:Fermer`, { duration: 5000 });
      }
    });
  }

  /** Garde la suggestion ouverte si elle est encore dans l'onglet, sinon ouvre la première. */
  private keepSelection(): void {
    const id = this.selected?.id;
    this.selected = this.rows.find(r => r.id === id) ?? this.rows[0] ?? null;
  }

  // ---- libellés ----
  standard(code: string): string { return standardLabel(code); }
  clause(standardCode: string, clauseCode: string): string { return clauseLabel(standardCode, clauseCode); }
  verdict(s: EvidenceSuggestion): string { return verdictLabel(s.verdict); }
  link(s: EvidenceSuggestion): string { return linkLabel(s.linkType); }
  version(s: EvidenceSuggestion): string { return versionLabel(s.documentVersionStatus, s.documentSigned); }
  refusal(reason: RefusalReason | null): string { return refusalLabel(reason); }
  trackById(_: number, s: EvidenceSuggestion): string { return s.id; }
}
