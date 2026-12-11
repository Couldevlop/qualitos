import { Component, OnDestroy, OnInit } from '@angular/core';
import { MatDialog, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Subscription } from 'rxjs';
import { finalize } from 'rxjs/operators';

import { AuthzService } from '../../../../core/authz/authz.service';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { ConfirmDialogComponent } from '../../../../shared/ui/confirm-dialog/confirm-dialog.component';
import { DmaicService } from '../../dmaic.service';
import { DeviceSummary, UpdateDeviceRequest } from '../../dmaic.types';
import { pokaYokeMechanismLabel, pokaYokeTypeLabel } from '../../pokayoke.labels';
import {
  PokaYokeCreateDialogComponent,
  PokaYokeEditDialogData
} from '../pokayoke-create-dialog/pokayoke-create-dialog.component';

/**
 * La bibliothèque de détrompeurs : le catalogue de la plateforme, qui se lit,
 * et la bibliothèque du client, dont les dispositifs se modifient ou se
 * retirent avec le droit `dmaic.manage`.
 */
@Component({
  selector: 'qos-pokayoke-library-dialog',
  templateUrl: './pokayoke-library-dialog.component.html',
  styleUrls: ['./pokayoke-library-dialog.component.scss'],
  standalone: false
})
export class PokaYokeLibraryDialogComponent implements OnInit, OnDestroy {

  devices: DeviceSummary[] = [];
  loading = true;
  loadError: string | null = null;
  canManage = false;
  /** Vrai dès qu'un dispositif a été modifié ou retiré : la page hôte relit ses affectations. */
  changed = false;

  readonly typeLabel = pokaYokeTypeLabel;
  readonly mechanismLabel = pokaYokeMechanismLabel;

  private readonly subs = new Subscription();

  constructor(
    private readonly svc: DmaicService,
    private readonly authz: AuthzService,
    private readonly dialog: MatDialog,
    private readonly snack: MatSnackBar,
    private readonly dialogRef: MatDialogRef<PokaYokeLibraryDialogComponent, boolean>
  ) {}

  ngOnInit(): void {
    this.subs.add(this.authz.can('dmaic.manage').subscribe(ok => (this.canManage = ok)));
    this.refresh();
  }

  ngOnDestroy(): void {
    this.subs.unsubscribe();
  }

  refresh(): void {
    this.loading = true;
    this.svc.listDevices(0, 100)
      .pipe(finalize(() => (this.loading = false)))
      .subscribe({
        next: page => { this.devices = page.content; this.loadError = null; },
        error: err => {
          // eslint-disable-next-line no-console
          console.warn('[pokayoke-library] catalog failed', err?.status, err?.error?.title);
          this.loadError = safeErrorMessage(err, $localize`:@@dmaic.pokayoke.catalog-unavailable:Catalogue Poka-Yoke indisponible.`);
        }
      });
  }

  /** Seuls les dispositifs du client se modifient : le catalogue partagé se lit. */
  editable(d: DeviceSummary): boolean {
    return this.canManage && !!d.own;
  }

  edit(d: DeviceSummary): void {
    this.svc.getDevice(d.id).subscribe({
      next: device => {
        this.dialog.open<PokaYokeCreateDialogComponent, PokaYokeEditDialogData, UpdateDeviceRequest>(
          PokaYokeCreateDialogComponent,
          { data: { device }, autoFocus: 'first-tabbable', restoreFocus: true, panelClass: 'qos-dialog-panel' }
        ).afterClosed().subscribe(demande => {
          if (!demande) return;
          this.svc.updateDevice(d.id, demande).subscribe({
            next: () => {
              this.changed = true;
              this.snack.open($localize`:@@pokayoke.library.updated:Détrompeur modifié.`, undefined, { duration: 3000 });
              this.refresh();
            },
            error: err => this.fail(err, $localize`:@@pokayoke.library.error-update:Le détrompeur n'a pas pu être modifié.`)
          });
        });
      },
      error: err => this.fail(err, $localize`:@@dmaic.pokayoke.catalog-unavailable:Catalogue Poka-Yoke indisponible.`)
    });
  }

  remove(d: DeviceSummary): void {
    this.dialog.open(ConfirmDialogComponent, {
      data: {
        title: $localize`:@@pokayoke.library.delete-title:Retirer ce détrompeur de la bibliothèque ?`,
        message: $localize`:@@pokayoke.library.delete-message:Il ne pourra plus être assigné à un projet.`,
        confirmLabel: $localize`:@@common.delete:Supprimer`,
        cancelLabel: $localize`:@@common.cancel:Annuler`,
        danger: true
      }
    }).afterClosed().subscribe(ok => {
      if (!ok) return;
      this.svc.deleteDevice(d.id).subscribe({
        next: () => {
          this.changed = true;
          this.snack.open($localize`:@@pokayoke.library.deleted:Détrompeur retiré de la bibliothèque.`, undefined, { duration: 3000 });
          this.refresh();
        },
        error: err => {
          // Un refus 409 a une seule cause ici : le dispositif est déployé.
          // Le message générique « rechargez la page » n'aiderait en rien.
          if (err?.status === 409) {
            this.snack.open(
              $localize`:@@pokayoke.library.error-deployed:Ce détrompeur est déployé sur un projet : détachez-le d'abord.`,
              $localize`:@@common.ok:OK`, { duration: 5000 });
            return;
          }
          this.fail(err, $localize`:@@pokayoke.library.error-delete:Le détrompeur n'a pas pu être retiré.`);
        }
      });
    });
  }

  close(): void {
    this.dialogRef.close(this.changed);
  }

  private fail(err: unknown, fallback: string): void {
    // eslint-disable-next-line no-console
    console.warn('[pokayoke-library] failed', (err as { status?: number })?.status);
    this.snack.open(safeErrorMessage(err, fallback), $localize`:@@common.ok:OK`, { duration: 5000 });
  }
}
