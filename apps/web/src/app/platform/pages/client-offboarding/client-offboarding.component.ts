import { Component, Inject, LOCALE_ID, OnDestroy, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute } from '@angular/router';
import { Subscription, interval } from 'rxjs';
import { finalize, switchMap } from 'rxjs/operators';

import { AuthService } from '../../../core/auth/auth.service';
import { safeErrorMessage } from '../../../core/http/error-message';
import { ConfirmDialogComponent } from '../../../shared/ui/confirm-dialog/confirm-dialog.component';
import { OffboardingService } from '../../offboarding.service';
import {
  OFFBOARDING_ERRORS, OffboardingStatus, OffboardingStepName, OffboardingView
} from '../../offboarding.types';

/** Les états où un travail de fond tourne : l'écran fait le point toutes les cinq secondes. */
export const POLLED_STATUSES: readonly OffboardingStatus[] = ['EXPORTING', 'PURGING'];
export const POLL_INTERVAL_MS = 5000;

const DAY_MS = 24 * 60 * 60 * 1000;

/**
 * La fin de contrat d'un client : export complet, puis effacement certifié.
 *
 * <p>L'écran ne décide rien : le délai de trente jours, le second facteur et la
 * concordance du nom retapé sont vérifiés par le serveur. Il les rend visibles
 * avant le geste — un bouton qui échoue après coup se lit comme une panne — et
 * affiche le refus du serveur tel quel quand il survient.
 */
@Component({
  selector: 'qos-client-offboarding',
  standalone: false,
  templateUrl: './client-offboarding.component.html',
  styleUrls: ['./client-offboarding.component.scss']
})
export class ClientOffboardingComponent implements OnInit, OnDestroy {

  tenantId = '';
  /** Le nom et l'identifiant transmis par la liste, tant qu'aucun état n'est revenu du serveur. */
  knownName = '';
  knownSlug = '';

  view: OffboardingView | null = null;
  loading = true;
  notStarted = false;
  loadError = '';
  actionError = '';
  busy = false;
  typedName = '';

  private poll: Subscription | null = null;
  private readonly bytes: Intl.NumberFormat[];

  constructor(
    private readonly route: ActivatedRoute,
    private readonly service: OffboardingService,
    private readonly auth: AuthService,
    private readonly dialog: MatDialog,
    private readonly snack: MatSnackBar,
    @Inject(LOCALE_ID) locale: string
  ) {
    this.bytes = ['byte', 'kilobyte', 'megabyte', 'gigabyte'].map(unit =>
      new Intl.NumberFormat(locale, { style: 'unit', unit, unitDisplay: 'short', maximumFractionDigits: 1 }));
  }

  ngOnInit(): void {
    this.tenantId = this.route.snapshot.paramMap.get('tenantId') ?? '';
    const state = (typeof history !== 'undefined' ? history.state : null) as
      { tenantName?: string; tenantSlug?: string } | null;
    this.knownName = state?.tenantName ?? '';
    this.knownSlug = state?.tenantSlug ?? '';
    this.load();
  }

  ngOnDestroy(): void {
    this.stopPolling();
  }

  get clientName(): string {
    return this.view?.tenantName || this.knownName || this.tenantId;
  }

  load(): void {
    this.loading = true;
    this.loadError = '';
    this.service.get(this.tenantId)
      .pipe(finalize(() => (this.loading = false)))
      .subscribe({
        next: v => this.apply(v),
        error: (err: HttpErrorResponse) => {
          if (err?.status === 404) {
            this.view = null;
            this.notStarted = true;
            return;
          }
          this.loadError = safeErrorMessage(err,
            $localize`:@@platform.offboarding.load-failed:L'état de la fin de contrat n'a pas pu être chargé.`);
        }
      });
  }

  // ------------------------------------------------------------ étape 1 : export

  confirmExport(): void {
    this.dialog.open(ConfirmDialogComponent, {
      panelClass: 'qos-dialog-panel',
      data: {
        title: $localize`:@@platform.offboarding.export-confirm-title:Lancer la fin de contrat ?`,
        message: $localize`:@@platform.offboarding.export-confirm-message:Le client est désactivé et tous ses comptes utilisateurs sont désactivés et déconnectés, pour que ses données ne changent plus pendant l'export. Ses données ne sont pas effacées à cette étape.`,
        confirmLabel: $localize`:@@platform.offboarding.export-confirm-action:Geler et exporter`,
        destructive: true
      }
    }).afterClosed().subscribe(ok => {
      if (ok) this.startExport();
    });
  }

  startExport(): void {
    this.run(this.service.startExport(this.tenantId),
      $localize`:@@platform.offboarding.export-failed:L'export n'a pas pu être lancé.`);
  }

  downloadArchive(): void {
    this.actionError = '';
    this.busy = true;
    this.service.exportLink(this.tenantId)
      .pipe(finalize(() => (this.busy = false)))
      .subscribe({
        next: link => this.openUrl(link.url),
        error: err => {
          if (this.problemType(err) === OFFBOARDING_ERRORS.stepUpRequired) {
            this.askForSecondFactor();
            return;
          }
          this.actionError = safeErrorMessage(err,
            $localize`:@@platform.offboarding.link-failed:Le lien de téléchargement n'a pas pu être obtenu.`);
        }
      });
  }

  // ------------------------------------------------------------ délai

  /** Le nombre de jours, arrondi au-dessus, avant que l'effacement soit permis ; 0 s'il l'est. */
  get daysBeforePurge(): number {
    const limit = this.purgeNotBefore();
    if (limit === null) return 0;
    return Math.max(0, Math.ceil((limit - this.now()) / DAY_MS));
  }

  get purgeAllowedByDate(): boolean {
    const limit = this.purgeNotBefore();
    return limit !== null && this.now() >= limit;
  }

  get daysLabel(): string {
    const days = this.daysBeforePurge;
    return $localize`:@@platform.offboarding.days-left:Encore ${days}:days: jour(s) avant l'effacement possible.`;
  }

  // ------------------------------------------------------------ étape 2 : effacement

  get nameMatches(): boolean {
    return !!this.view && this.typedName === this.view.tenantName;
  }

  get canPurge(): boolean {
    return !!this.view && (this.view.status === 'EXPORT_READY' || this.view.status === 'PURGING')
      && this.purgeAllowedByDate && this.nameMatches && !this.busy;
  }

  purge(): void {
    if (!this.canPurge || !this.view) return;
    this.actionError = '';
    this.busy = true;
    this.service.purge(this.tenantId, this.typedName)
      .pipe(finalize(() => (this.busy = false)))
      .subscribe({
        next: v => this.apply(v),
        error: (err: HttpErrorResponse) => {
          if (this.problemType(err) === OFFBOARDING_ERRORS.stepUpRequired) {
            this.askForSecondFactor();
            return;
          }
          this.actionError = this.refusal(err)
            ?? safeErrorMessage(err, $localize`:@@platform.offboarding.purge-failed:L'effacement n'a pas pu être lancé.`);
        }
      });
  }

  /**
   * Les refus que le serveur nomme (délai, nom, état) : sa phrase, qu'il rédige
   * pour l'éditeur, est affichée telle quelle ; à défaut, la nôtre. Les autres
   * erreurs passent par le filtre commun, qui n'affiche jamais un détail brut.
   */
  private refusal(err: HttpErrorResponse): string | null {
    const type = this.problemType(err);
    let fallback: string;
    switch (type) {
      case OFFBOARDING_ERRORS.tooEarly:
        fallback = $localize`:@@platform.offboarding.too-early:L'effacement n'est permis que trente jours après l'export.`;
        break;
      case OFFBOARDING_ERRORS.nameMismatch:
        fallback = $localize`:@@platform.offboarding.name-mismatch:Le nom saisi ne correspond pas au nom du client.`;
        break;
      case OFFBOARDING_ERRORS.state:
        fallback = $localize`:@@platform.offboarding.wrong-state:La fin de contrat n'est pas à une étape qui permet l'effacement.`;
        break;
      default:
        return null;
    }
    const detail = (err.error as { detail?: unknown } | null)?.detail;
    if (typeof detail === 'string') {
      const text = detail.trim();
      if (text.length > 0 && text.length <= 300 && !text.includes('\n')) return text;
    }
    return fallback;
  }

  stepLabel(step: OffboardingStepName): string {
    switch (step) {
      case 'QUALITY_ENGINE':
        return $localize`:@@platform.offboarding.step-quality-engine:Données qualité, fichiers et index IA`;
      case 'IOT_HUB':
        return $localize`:@@platform.offboarding.step-iot-hub:Données IoT`;
      case 'IDENTITY':
        return $localize`:@@platform.offboarding.step-identity:Comptes de connexion`;
      case 'CORE':
        return $localize`:@@platform.offboarding.step-core:Données du socle`;
    }
  }

  statusLabel(status: OffboardingStatus | null): string {
    switch (status) {
      case 'EXPORTING': return $localize`:@@platform.offboarding.status-exporting:Export en cours`;
      case 'EXPORT_FAILED': return $localize`:@@platform.offboarding.status-export-failed:Export échoué`;
      case 'EXPORT_READY': return $localize`:@@platform.offboarding.status-export-ready:Export prêt`;
      case 'PURGING': return $localize`:@@platform.offboarding.status-purging:Effacement en cours`;
      case 'PURGED': return $localize`:@@platform.offboarding.status-purged:Données effacées`;
      default: return $localize`:@@platform.offboarding.status-none:Aucune fin de contrat engagée`;
    }
  }

  // ------------------------------------------------------------ certificat

  downloadCertificate(): void {
    this.actionError = '';
    this.busy = true;
    this.service.certificate(this.tenantId)
      .pipe(finalize(() => (this.busy = false)))
      .subscribe({
        next: blob => this.saveBlob(blob, `certificat-effacement-${this.knownSlug || this.tenantId}.pdf`),
        error: err => (this.actionError = safeErrorMessage(err,
          $localize`:@@platform.offboarding.certificate-failed:Le certificat n'a pas pu être téléchargé.`))
      });
  }

  formatBytes(size: number): string {
    let value = size;
    let unit = 0;
    while (value >= 1024 && unit < this.bytes.length - 1) {
      value /= 1024;
      unit++;
    }
    return this.bytes[unit].format(value);
  }

  // ------------------------------------------------------------ interne

  /** L'heure courante ; isolée pour que le décompte se teste. */
  protected now(): number {
    return Date.now();
  }

  protected openUrl(url: string): void {
    const a = document.createElement('a');
    a.href = url;
    a.rel = 'noopener';
    a.click();
  }

  protected saveBlob(blob: Blob, filename: string): void {
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    a.click();
    setTimeout(() => URL.revokeObjectURL(url));
  }

  private purgeNotBefore(): number | null {
    const raw = this.view?.purgeNotBefore;
    return raw ? Date.parse(raw) : null;
  }

  private run(call: ReturnType<OffboardingService['startExport']>, fallback: string): void {
    this.actionError = '';
    this.busy = true;
    call.pipe(finalize(() => (this.busy = false))).subscribe({
      next: v => this.apply(v),
      error: err => {
        if (this.problemType(err) === OFFBOARDING_ERRORS.stepUpRequired) {
          this.askForSecondFactor();
          return;
        }
        this.actionError = safeErrorMessage(err, fallback);
      }
    });
  }

  private apply(view: OffboardingView): void {
    this.view = view;
    this.notStarted = false;
    if (POLLED_STATUSES.includes(view.status)) {
      this.startPolling();
    } else {
      this.stopPolling();
    }
  }

  private startPolling(): void {
    if (this.poll) return;
    this.poll = interval(POLL_INTERVAL_MS)
      .pipe(switchMap(() => this.service.sync(this.tenantId)))
      .subscribe({
        next: v => this.apply(v),
        error: err => {
          this.poll = null;
          if (this.problemType(err) === OFFBOARDING_ERRORS.stepUpRequired) {
            this.askForSecondFactor();
            return;
          }
          this.actionError = safeErrorMessage(err,
            $localize`:@@platform.offboarding.sync-failed:Le point d'avancement n'a pas pu être fait. Rechargez la page.`);
        }
      });
  }

  private stopPolling(): void {
    this.poll?.unsubscribe();
    this.poll = null;
  }

  private problemType(err: HttpErrorResponse): string | undefined {
    return (err?.error as { type?: string } | null)?.type;
  }

  /** Export, lien, scellement et effacement exigent un second facteur : on redemande le palier, sans déconnecter. */
  private askForSecondFactor(): void {
    const ref = this.snack.open(
      $localize`:@@platform.offboarding.step-up:Cette action exige votre code à usage unique.`,
      $localize`:@@stepup.reauthenticate:Se réauthentifier`,
      { duration: 10000 });
    ref.onAction().subscribe(() => {
      if (!this.auth.stepUp(`/platform/clients/${this.tenantId}/offboarding`)) {
        this.snack.open($localize`:@@stepup.unavailable:Second facteur indisponible sur cet environnement.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
      }
    });
  }
}
