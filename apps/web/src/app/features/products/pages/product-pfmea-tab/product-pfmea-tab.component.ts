import { Component, Input, OnInit } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { forkJoin, of } from 'rxjs';
import { catchError, map, switchMap } from 'rxjs/operators';

import { AuthService } from '../../../../core/auth/auth.service';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { ConfirmDialogComponent } from '../../../../shared/ui/confirm-dialog/confirm-dialog.component';
import { FmeaService } from '../../../fmea/fmea.service';
import {
  FmeaCreateDialogComponent,
  FmeaCreateDialogData
} from '../../../fmea/pages/fmea-create-dialog/fmea-create-dialog.component';
import { FmeaItemDialogComponent } from '../../../fmea/pages/fmea-item-dialog/fmea-item-dialog.component';
import {
  FmeaReferenceDialogComponent
} from '../../../fmea/pages/fmea-reference-dialog/fmea-reference-dialog.component';
import { ActionPriority, FmeaItemResponse, FmeaProjectResponse } from '../../../fmea/fmea.types';
import { ProductsService } from '../../products.service';
import { RevisionRequestView } from '../../products.types';

/**
 * L'analyse de risque du produit, triée par priorité d'action — et modifiable.
 *
 * <p>Le tri se fait par AP décroissante PUIS par RPN décroissant. Trier par le
 * seul RPN reproduirait exactement le défaut que l'AP corrige : le produit des
 * trois notes donne le même 120 pour une défaillance grave et pour une
 * défaillance fréquente et bénigne.
 *
 * <p><b>Les lignes s'ajoutent, se modifient et se suppriment ici</b>, avec le
 * dialogue du module FMEA ({@link FmeaItemModule}) et non une copie : une règle
 * de cotation ajoutée là-bas vaut ici, et la même saisie ne peut pas donner deux
 * RPN différents selon la porte prise. L'onglet était auparavant en lecture
 * seule, ce qui obligeait à quitter la fiche produit, retrouver le projet dans
 * le module FMEA et y revenir — pour corriger une note de 4 en 5.
 *
 * <p>Ce que cet onglet garde en propre, et que l'écran FMEA n'a pas : la
 * priorité d'action (AP) qui porte le tri, et le drapeau des lignes visées par
 * une demande de révision du produit.
 */
@Component({
  selector: 'qos-product-pfmea-tab',
  templateUrl: './product-pfmea-tab.component.html',
  styleUrls: ['./product-pfmea-tab.component.scss'],
  standalone: false
})
export class ProductPfmeaTabComponent implements OnInit {

  @Input() productId = '';

  readonly columns = [
    'sequenceNo', 'function', 'failureMode', 'failureEffect',
    'sod', 'rpn', 'sodAfter', 'rpnAfter', 'ap', 'flag', 'actions'
  ];

  project?: FmeaProjectResponse;
  items: FmeaItemResponse[] = [];
  /** Identifiants des lignes visées par une proposition en attente. */
  flagged = new Set<string>();
  loading = false;

  private static readonly PRIORITY_ORDER: Record<ActionPriority, number> = {
    HIGH: 0, MEDIUM: 1, LOW: 2
  };

  constructor(
    private readonly fmea: FmeaService,
    private readonly products: ProductsService,
    private readonly auth: AuthService,
    private readonly dialog: MatDialog,
    private readonly snack: MatSnackBar
  ) {}

  /**
   * Approuver une analyse de risque est une SIGNATURE, pas une saisie.
   *
   * <p>Les mêmes rôles que pour le plan de surveillance, et pour la même
   * raison : les deux documents sont les deux faces d'une même décision, et
   * demander deux autorités différentes pour les mettre en vigueur laisserait
   * le PFMEA en vigueur signé par quelqu'un qui ne peut pas signer le plan
   * qui en découle.
   */
  get canApprove(): boolean {
    return this.auth.hasAnyRole(['DIRECTOR_QUALITY', 'ADMIN_TENANT', 'SUPER_ADMIN']);
  }

  /**
   * ROUVRIR LE PFMEA POUR RÉVISION, et le remettre en vigueur ensuite.
   *
   * <p>Les deux gestes existaient pour le plan de surveillance et nulle part
   * pour le PFMEA, alors que la clôture d'un écart pose la même question des
   * deux côtés : « le PFMEA du produit a-t-il été impacté ? ». Répondre « oui »
   * engage sa révision, et il fallait quitter la fiche produit pour le module
   * FMEA, y retrouver le projet, le rouvrir, revenir corriger les lignes, puis
   * repartir le remettre en vigueur.
   *
   * <p>Le serveur tient les règles : la réouverture incrémente la révision et
   * n'accepte qu'un projet en vigueur ; la remise en vigueur refuse un projet
   * archivé et refuse d'en mettre deux du même type sur un produit. L'écran
   * n'offre donc le geste que là où il aboutit.
   */
  /**
   * OUVRIR LE PREMIER BROUILLON DE PFMEA, depuis la fiche du produit.
   *
   * <p>Le plan de surveillance l'offrait, le PFMEA non : l'onglet constatait
   * l'absence et renvoyait au module FMEA, où il fallait créer le projet, puis
   * revenir le rattacher au produit. Trois écrans pour un document qui ne
   * concerne que ce produit.
   *
   * <p>LE CODE VIENT DE L'AUTEUR, et non d'une règle d'ici. Le code d'un
   * projet FMEA est unique PAR CLIENT : un code fabriqué sur l'année — tel que
   * le plan de surveillance se le permet par phase — collisionnerait entre deux
   * produits du même client, et le second se verrait refuser son brouillon sans
   * comprendre pourquoi.
   *
   * <p>Le type, lui, est imposé : cet onglet ne lit que les projets de
   * processus, et laisser choisir permettrait de créer ici un DFMEA qui n'y
   * apparaîtrait jamais.
   */
  createDraft(): void {
    this.dialog.open(FmeaCreateDialogComponent, {
      data: { productId: this.productId, lockedType: 'PROCESS_FMEA' } as FmeaCreateDialogData,
      autoFocus: 'first-tabbable', restoreFocus: true,
      panelClass: ['qos-dialog-panel']
    }).afterClosed().subscribe((cree?: FmeaProjectResponse) => {
      // Le dialogue porte sa propre erreur : ici on ne recharge que ce qui a
      // abouti. Recharger sur un renoncement rallumerait le voyant pour rien.
      if (cree) {
        this.load();
      }
    });
  }

  openRevision(): void {
    const projet = this.project;
    if (!projet) return;
    this.fmea.reopen(projet.id).subscribe({
      next: () => this.load(),
      error: () => this.fail(
        $localize`:@@pfmea.revision-failed:Ouverture de révision impossible.`)
    });
  }

  approve(): void {
    const projet = this.project;
    if (!projet) return;
    this.fmea.activate(projet.id).subscribe({
      next: () => this.load(),
      error: err => this.fail(safeErrorMessage(
        err, $localize`:@@pfmea.approve-failed:Approbation impossible.`))
    });
  }

  private fail(message: string): void {
    this.loading = false;
    this.snack.open(message, $localize`:@@common.ok:OK`, { duration: 4000 });
  }

  /**
   * Ouvre le référentiel de cotation : les barèmes S/O/D du tenant et l'exemple
   * de PFMEA.
   *
   * <p>Il s'ouvre ICI parce que c'est ici qu'on cote. Renvoyer l'évaluateur
   * chercher l'échelle ailleurs revient à lui demander un chiffre de 1 à 10
   * sans lui dire ce que le 8 signifie dans SON organisation.
   */
  openReference(): void {
    this.dialog.open(FmeaReferenceDialogComponent, {
      autoFocus: 'first-tabbable', restoreFocus: true,
      panelClass: ['qos-dialog-panel', 'qos-dialog-panel--wide']
    });
  }

  ngOnInit(): void {
    this.load();
  }

  /**
   * Un PFMEA archivé se lit mais ne se modifie plus, et l'absence de projet
   * n'est pas un projet vide : dans les deux cas la saisie est fermée.
   */
  get editable(): boolean {
    return !!this.project && this.project.status !== 'ARCHIVED';
  }

  /**
   * Une ligne au-delà du seuil du projet peut devenir un risque du registre.
   *
   * <p>Le seuil est relu sur le PROJET et non sur le drapeau `critical` porté
   * par la ligne : ce drapeau a été calculé à l'écriture, et le seuil du projet
   * a pu bouger depuis. Le serveur revérifie de toute façon.
   */
  isCritical(item: FmeaItemResponse): boolean {
    return !!this.project && item.rpn >= this.project.criticalRpnThreshold;
  }

  openAddItem(): void {
    if (!this.project) return;
    const ref = this.dialog.open(FmeaItemDialogComponent, {
      data: { projectId: this.project.id, criticalRpnThreshold: this.project.criticalRpnThreshold },
      autoFocus: 'first-tabbable', restoreFocus: true,
      panelClass: 'qos-dialog-panel'
    });
    ref.afterClosed().subscribe(created => { if (created) this.load(); });
  }

  openEditItem(item: FmeaItemResponse): void {
    if (!this.project) return;
    const ref = this.dialog.open(FmeaItemDialogComponent, {
      data: { projectId: this.project.id, item, criticalRpnThreshold: this.project.criticalRpnThreshold },
      autoFocus: 'first-tabbable', restoreFocus: true,
      panelClass: 'qos-dialog-panel'
    });
    ref.afterClosed().subscribe(updated => { if (updated) this.load(); });
  }

  removeItem(item: FmeaItemResponse): void {
    const projet = this.project;
    if (!projet) return;
    const ref = this.dialog.open(ConfirmDialogComponent, {
      data: {
        title: $localize`:@@fmea.detail.delete-item-title:Supprimer l'item ?`,
        message: $localize`:@@fmea.detail.delete-item-message:Item #${item.sequenceNo}:seq: (RPN = ${item.rpn}:rpn:) sera supprimé.`,
        confirmLabel: $localize`:@@common.delete:Supprimer`,
        cancelLabel: $localize`:@@common.cancel:Annuler`,
        danger: true
      }
    });
    ref.afterClosed().subscribe(ok => {
      if (!ok) return;
      this.fmea.deleteItem(projet.id, item.id).subscribe({
        // On RECHARGE plutôt que de retirer la ligne du tableau : les rangs et
        // le marquage de révision viennent du serveur, et une liste rafistolée
        // localement finirait par diverger de ce qu'il porte.
        next: () => this.load(),
        error: err => this.snack.open(
          safeErrorMessage(err, $localize`:@@fmea.detail.delete-item-failed:Suppression impossible.`),
          $localize`:@@common.ok:OK`, { duration: 4000 })
      });
    });
  }

  isFlagged(item: FmeaItemResponse): boolean {
    return this.flagged.has(item.id);
  }

  tone(priority?: ActionPriority): string {
    if (priority === 'HIGH') return 'danger';
    if (priority === 'MEDIUM') return 'warning';
    return 'neutral';
  }

  /** Charge le projet, ses lignes et les demandes de révision qui les visent. */
  private load(): void {
    // `loading` est un champ simple, posé AVANT l'abonnement : le patron
    // queueMicrotask ne vaut que pour un Subject poussé depuis une souscription.
    // Ici il produirait l'inverse — un flux synchrone rendrait la main avant la
    // micro-tâche, qui rallumerait le voyant sur une liste déjà chargée.
    this.loading = true;
    forkJoin({
      items: this.fmea.list(0, 50, undefined, 'PROCESS_FMEA', this.productId).pipe(
        switchMap(page => {
          this.project = page.content.find(p => p.status === 'ACTIVE') ?? page.content[0];
          return this.project
            ? this.fmea.listItems(this.project.id).pipe(map(items => items.content))
            : of([] as FmeaItemResponse[]);
        })
      ),
      // Le marquage est un confort : s'il tombe, le tableau reste lisible.
      requests: this.products.revisionRequests(this.productId).pipe(
        catchError(() => of([] as RevisionRequestView[])))
    }).subscribe({
      next: ({ items, requests }) => {
        this.items = this.sorted(items);
        this.flagged = new Set(requests
          .filter(request => request.targetType === 'PFMEA_ITEM' && !!request.targetId)
          .map(request => request.targetId as string));
        this.loading = false;
      },
      error: () => {
        this.loading = false;
        this.snack.open($localize`:@@pfmea.load-failed:PFMEA indisponible.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
      }
    });
  }

  private sorted(items: FmeaItemResponse[]): FmeaItemResponse[] {
    return [...items].sort((a, b) => {
      const byPriority = this.rank(a.actionPriority) - this.rank(b.actionPriority);
      return byPriority !== 0 ? byPriority : b.rpn - a.rpn;
    });
  }

  /** Une ligne non cotée passe en dernier : elle ne dit rien, pas même « faible ». */
  private rank(priority?: ActionPriority): number {
    return priority ? ProductPfmeaTabComponent.PRIORITY_ORDER[priority] : 3;
  }
}
