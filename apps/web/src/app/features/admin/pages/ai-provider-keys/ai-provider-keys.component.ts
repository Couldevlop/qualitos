import { Component, EventEmitter, Input, OnDestroy, OnInit, Output } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Subject, takeUntil } from 'rxjs';

import { AuthService } from '../../../../core/auth/auth.service';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { AiProviderKeysService } from '../../ai-keys/ai-provider-keys.service';
import {
  AiKeyedProvider, AiKeyScope, AiProviderKeyListing, AiProviderKeyView
} from '../../ai-keys/ai-provider-keys.types';

/** Le refus du second facteur se reconnaît à son TYPE : un manque de droit répond lui aussi 403. */
const STEP_UP_TYPE = 'https://qualitos.io/errors/step-up-required';

/** Les bornes du serveur, pour refuser avant l'envoi ce qu'il refuserait. */
const MIN_LENGTH = 16;
const MAX_LENGTH = 512;

/**
 * Les clés d'API des fournisseurs d'IA externes (ADR 0169), pour les DEUX
 * consoles : la clé de la plateforme chez l'éditeur, la clé propre du client
 * chez son administrateur.
 *
 * <p>Une clé saisie ne revient jamais : le serveur n'en rend que les quatre
 * derniers caractères, la date et l'auteur. Le champ repart donc vide après
 * l'enregistrement, et la clé n'est gardée nulle part dans le navigateur — si
 * le second facteur est demandé, il faudra la saisir de nouveau.
 */
@Component({
  selector: 'qos-ai-provider-keys',
  templateUrl: './ai-provider-keys.component.html',
  styleUrls: ['./ai-provider-keys.component.scss'],
  standalone: false
})
export class AiProviderKeysComponent implements OnInit, OnDestroy {

  @Input() scope: AiKeyScope = 'tenant';

  /** Une clé posée ou retirée : la politique d'IA voisine relit les fournisseurs utilisables. */
  @Output() readonly changed = new EventEmitter<void>();

  listing: AiProviderKeyListing | null = null;
  drafts: Record<AiKeyedProvider, string> = { anthropic: '', mistral: '' };
  busy: AiKeyedProvider | null = null;
  loading = false;
  failed = false;

  readonly labels: Record<AiKeyedProvider, string> = {
    anthropic: $localize`:@@admin.ai.provider.anthropic:Anthropic`,
    mistral: $localize`:@@admin.ai.provider.mistral:Mistral AI`
  };

  private readonly destroy$ = new Subject<void>();

  constructor(
    private readonly service: AiProviderKeysService,
    private readonly auth: AuthService,
    private readonly snack: MatSnackBar
  ) {}

  ngOnInit(): void {
    this.charger();
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  charger(): void {
    this.loading = true;
    this.failed = false;
    this.service.list(this.scope).subscribe({
      next: l => {
        this.loading = false;
        this.listing = l;
      },
      error: err => {
        this.loading = false;
        this.failed = true;
        this.echouer(err, $localize`:@@ai-keys.load-failed:Les clés des fournisseurs n'ont pas pu être chargées.`);
      }
    });
  }

  get platform(): boolean {
    return this.scope === 'platform';
  }

  /** La saisie a la forme d'une clé : sans espace, ni trop courte ni trop longue. */
  valide(provider: AiKeyedProvider): boolean {
    const v = this.drafts[provider].trim();
    return v.length >= MIN_LENGTH && v.length <= MAX_LENGTH && !/\s/.test(v);
  }

  enregistrer(k: AiProviderKeyView): void {
    if (!this.valide(k.provider) || this.busy) {
      return;
    }
    this.busy = k.provider;
    this.service.set(this.scope, k.provider, this.drafts[k.provider].trim()).subscribe({
      next: l => {
        this.busy = null;
        this.listing = l;
        // Le champ repart vide : la clé ne se relit pas, et la laisser affichée
        // ferait croire qu'on la relit.
        this.drafts[k.provider] = '';
        this.changed.emit();
        this.snack.open($localize`:@@ai-keys.saved:Clé enregistrée.`,
          $localize`:@@common.close:Fermer`, { duration: 4000 });
      },
      error: err => {
        this.busy = null;
        this.refuser(err, $localize`:@@ai-keys.save-failed:La clé n'a pas pu être enregistrée.`);
      }
    });
  }

  retirer(k: AiProviderKeyView): void {
    if (this.busy) {
      return;
    }
    this.busy = k.provider;
    this.service.remove(this.scope, k.provider).subscribe({
      next: l => {
        this.busy = null;
        this.listing = l;
        this.changed.emit();
        this.snack.open($localize`:@@ai-keys.removed:Clé retirée.`,
          $localize`:@@common.close:Fermer`, { duration: 4000 });
      },
      error: err => {
        this.busy = null;
        this.refuser(err, $localize`:@@ai-keys.remove-failed:La clé n'a pas pu être retirée.`);
      }
    });
  }

  private refuser(err: unknown, parDefaut: string): void {
    const e = err as { status?: number; error?: { type?: string } };
    if (e?.status === 403 && e?.error?.type === STEP_UP_TYPE) {
      this.demanderLeSecondFacteur();
      return;
    }
    this.echouer(err, parDefaut);
  }

  private demanderLeSecondFacteur(): void {
    const ref = this.snack.open(
      $localize`:@@ai-keys.step-up:Changer une clé exige votre code à usage unique.`,
      $localize`:@@stepup.reauthenticate:Se réauthentifier`,
      { duration: 10000 });
    ref.onAction().pipe(takeUntil(this.destroy$)).subscribe(() => {
      if (!this.auth.stepUp(this.platform ? '/platform/ia' : '/admin/ia')) {
        this.snack.open(
          $localize`:@@stepup.unavailable:Second facteur indisponible sur cet environnement.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
      }
    });
  }

  private echouer(err: unknown, parDefaut: string): void {
    this.snack.open(safeErrorMessage(err, parDefaut),
      $localize`:@@common.close:Fermer`, { duration: 7000 });
  }
}
