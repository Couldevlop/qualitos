import { Component, Input, OnDestroy, OnInit } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Subscription, timer } from 'rxjs';

import { safeErrorMessage } from '../../../../core/http/error-message';
import { ConnectivityService } from '../../../../core/offline/connectivity.service';
import { NcPhoto } from '../../nc.types';
import { NcPhotoAnalysisService, PhotoAnalysis } from './nc-photo-analysis.service';

/** L'analyse tourne en arrière-plan : l'écran la relit à ce rythme. */
export const PHOTO_ANALYSIS_POLL_MS = 5000;

/** Les formats que le modèle local lit. */
const READABLE = ['image/jpeg', 'image/png'];

/**
 * Les défauts visibles sur les photos DÉJÀ JOINTES à l'écart, tels que l'IA locale
 * les décrit. Une aide à la lecture : rien n'en est recopié sur la fiche.
 */
@Component({
  selector: 'qos-nc-photo-analysis',
  templateUrl: './nc-photo-analysis.component.html',
  styleUrls: ['./nc-photo-analysis.component.scss'],
  standalone: false
})
export class NcPhotoAnalysisComponent implements OnInit, OnDestroy {

  @Input() ncId = '';

  @Input() set photos(all: NcPhoto[] | null) {
    this.readable = (all ?? []).filter(p => READABLE.includes((p.contentType ?? '').toLowerCase()));
  }

  readable: NcPhoto[] = [];
  readonly online$ = this.connectivity.online$;

  private analyses = new Map<string, PhotoAnalysis>();
  /** La photo dont la demande part : son bouton ne se clique pas deux fois. */
  startingId: string | null = null;
  private poll?: Subscription;

  constructor(
    private readonly svc: NcPhotoAnalysisService,
    private readonly connectivity: ConnectivityService,
    private readonly snack: MatSnackBar
  ) {}

  ngOnInit(): void {
    this.refresh();
  }

  ngOnDestroy(): void {
    this.poll?.unsubscribe();
  }

  analysisOf(photo: NcPhoto): PhotoAnalysis | undefined {
    return this.analyses.get(photo.id);
  }

  trackPhoto(_: number, photo: NcPhoto): string {
    return photo.id;
  }

  analyze(photo: NcPhoto): void {
    if (this.startingId) {
      return;
    }
    this.startingId = photo.id;
    this.svc.start(this.ncId, photo.id).subscribe({
      next: a => {
        this.startingId = null;
        this.analyses.set(a.photoId, a);
        this.watch();
      },
      error: e => {
        this.startingId = null;
        console.warn('[nc-photo-analysis] start failed', e?.status);
        this.snack.open(
          safeErrorMessage(e, $localize`:@@nc.photo-analysis.start-error:L'analyse n'a pas pu être lancée.`),
          $localize`:@@common.ok:OK`, { duration: 4000 });
      }
    });
  }

  /** Ce que dit l'écran d'une analyse qui n'a pas abouti. */
  failureText(a: PhotoAnalysis): string {
    switch (a.failure) {
      case 'EXTERNAL_PROVIDER':
        return $localize`:@@nc.photo-analysis.external:Votre organisation utilise un fournisseur d'IA externe : les photos ne lui sont pas envoyées, l'analyse n'est donc pas disponible.`;
      case 'MODEL_WITHOUT_IMAGES':
        return $localize`:@@nc.photo-analysis.no-vision:Le modèle d'IA installé ne lit pas les images : l'analyse n'est pas disponible sur cet environnement.`;
      case 'SATURATED':
      case 'TENANT_BUSY':
        return $localize`:@@nc.photo-analysis.busy:Trop d'analyses sont déjà en cours. Relancez dans quelques minutes.`;
      case 'EXPIRED':
        return $localize`:@@nc.photo-analysis.expired:L'analyse a dépassé son délai.`;
      default:
        return $localize`:@@nc.photo-analysis.failed:L'analyse n'a pas abouti.`;
    }
  }

  private refresh(): void {
    this.svc.latest(this.ncId).subscribe({
      next: list => {
        this.analyses = new Map(list.map(a => [a.photoId, a]));
        this.watch();
      },
      error: e => console.warn('[nc-photo-analysis] latest failed', e?.status)
    });
  }

  /** Relit tant qu'une analyse court, et s'arrête avec la dernière. */
  private watch(): void {
    const running = [...this.analyses.values()].some(a => a.status === 'RUNNING');
    if (!running) {
      this.poll?.unsubscribe();
      this.poll = undefined;
    } else if (!this.poll) {
      this.poll = timer(PHOTO_ANALYSIS_POLL_MS, PHOTO_ANALYSIS_POLL_MS).subscribe(() => this.refresh());
    }
  }
}
