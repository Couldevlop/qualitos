import { Component, LOCALE_ID, OnInit, Optional, inject } from '@angular/core';
import { FormControl } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { PageEvent } from '@angular/material/paginator';
import { ActivatedRoute, Router } from '@angular/router';
import { BehaviorSubject, Observable, combineLatest, of } from 'rxjs';
import { catchError, finalize, map, shareReplay, startWith, switchMap, tap } from 'rxjs/operators';

import { deferredView } from '../../../../core/rx/deferred-view';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { AccountNames } from '../../../../core/directory/directory-names';
import { DirectoryService } from '../../../../core/directory/directory.service';
import { CAPA_SOURCES, actionTypeLabel, capaCriticityLabel, capaOwnerLabel, capaSourceLabel, capaSourceRefLabel, capaTypeLabel, unnamedOwners } from '../../capa.labels';
import { CapaService } from '../../capa.service';
import { CapaActionType, CapaCaseResponse, CapaCriticity, CapaPage, CapaSourceType, CapaStatus } from '../../capa.types';
import {
  CapaCreateDialogComponent, CapaCreateDialogData, CapaCreatePrefill, CapaOpened
} from '../capa-create-dialog/capa-create-dialog.component';

const PAGE_SIZE_OPTIONS = [10, 20, 50, 100];
const MAX_PAGE_SIZE = 100;

/** Page vide emise quand le chargement echoue : vide la table et remet le compteur a zero. */
const EMPTY_PAGE = { content: [], totalElements: 0, totalPages: 0, number: 0, size: 0 };

/**
 * L'ordre dans lequel les natures se lisent : celui du traitement d'un écart —
 * on endigue d'abord, on corrige la cause, on prévient la récidive. Trier par
 * ordre alphabétique mettrait « Corrective » devant « Endiguement ».
 */
const ORDRE_DES_NATURES: readonly CapaActionType[] = ['CONTAINMENT', 'CORRECTIVE', 'PREVENTIVE'];

@Component({
  selector: 'qos-capa-list',
  templateUrl: './capa-list.component.html',
  styleUrls: ['./capa-list.component.scss'],
  standalone: false
})
export class CapaListComponent implements OnInit {

  readonly displayedColumns =
    ['title', 'type', 'criticity', 'status', 'owner', 'createdAt', 'dueDate'];

  /** Le nom du pilote des dossiers anciens qui ne l'ont pas recopié, lu dans l'annuaire (ADR 0091). */
  private readonly names = new AccountNames(this.directory);
  readonly statusFilter = new FormControl<CapaStatus | ''>('');

  /**
   * LES TROIS ÉTATS QU'ON FILTRE : ouvert, en cours, clos.
   *
   * <p>« Rejeté » quittait le choix : un dossier rejeté n'est pas une étape du
   * traitement mais une décision de ne pas le traiter, et on ne vient pas au
   * registre pour en faire la revue. Les dossiers des deux états retirés —
   * rejetés et clos après vérification — restent VISIBLES, sous « Tous » :
   * le choix se réduit, la liste ne se tronque pas.
   */
  readonly statuses: CapaStatus[] = ['OPEN', 'IN_PROGRESS', 'RESOLVED'];

  /**
   * L'échéance limite : ce qui tombe à cette date ou avant.
   *
   * <p>« Qu'est-ce qui tombe cette semaine » est la question qu'on pose à un
   * registre d'actions, et elle se tranchait à l'œil, colonne par colonne,
   * sur une liste paginée. Le filtre part au SERVEUR : retenir la page rendue
   * n'aurait gardé que les dossiers à échoir présents sur cette page, sous un
   * compteur qui annonce le total des autres.
   */
  readonly dueBeforeFilter = new FormControl<Date | null>(null);
  readonly criticityFilter = new FormControl<CapaCriticity | ''>('');
  readonly criticities: CapaCriticity[] = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW'];

  /**
   * L'origine du dossier. Cinq sources au choix : NC interne, NC externe,
   * projet DMAIC, risque, audit. Le filtre part au serveur, qui pagine.
   *
   * <p>« Autres sources » regroupe toutes les autres (détection interne,
   * carte de contrôle, alerte IoT…) : sans elle, leurs dossiers ne se
   * trouvaient que sous « Toutes ».
   */
  readonly sourceFilter = new FormControl<CapaSourceType | typeof CapaListComponent.AUTRES | ''>('');
  readonly sources: CapaSourceType[] =
    ['NON_CONFORMITY', 'EXTERNAL_NON_CONFORMITY', 'DMAIC_PROJECT', 'RISK', 'AUDIT'];
  static readonly AUTRES = 'AUTRES' as const;
  readonly AUTRES = CapaListComponent.AUTRES;

  /** Ce que le filtre envoie au serveur : une source, ou toutes celles hors des cinq. */
  private sourcesDemandees(choix: CapaSourceType | typeof CapaListComponent.AUTRES | '' | null):
      CapaSourceType | CapaSourceType[] | undefined {
    if (!choix) return undefined;
    if (choix !== CapaListComponent.AUTRES) return choix;
    return CAPA_SOURCES.map(s => s.value).filter(v => !this.sources.includes(v));
  }

  /**
   * Le pilote dont on veut les dossiers, par son COMPTE — jamais par son nom
   * (ADR 0088) : deux personnes peuvent porter le même, et un nom se réécrit.
   * Le filtre part au serveur, qui pagine : filtrer la page rendue n'aurait
   * montré que les dossiers de cette personne présents sur la page courante.
   */
  readonly ownerFilter = new FormControl<string | null>(null);

  readonly pageSizeOptions = PAGE_SIZE_OPTIONS;
  pageIndex = 0;
  pageSize = 20;
  totalElements = 0;

  cases$!: Observable<CapaCaseResponse[]>;
  private readonly loadingState$ = new BehaviorSubject<boolean>(false);
  readonly loading$ = deferredView(this.loadingState$);
  private readonly errorState$ = new BehaviorSubject<string | null>(null);
  readonly error$ = deferredView(this.errorState$);

  private readonly refresh$ = new BehaviorSubject<void>(undefined);
  private readonly page$ = new BehaviorSubject<{ index: number; size: number }>({ index: 0, size: 20 });

  constructor(
    private readonly svc: CapaService,
    private readonly dialog: MatDialog,
    private readonly router: Router,
    private readonly directory: DirectoryService,
    // Facultatif : la liste s'ouvre aussi hors routeur (bancs de test).
    @Optional() private readonly route?: ActivatedRoute
  ) {}

  ngOnInit(): void {
    this.openCreateFromLink();
    this.cases$ = combineLatest([
      this.statusFilter.valueChanges.pipe(startWith(this.statusFilter.value)),
      this.criticityFilter.valueChanges.pipe(startWith(this.criticityFilter.value)),
      this.ownerFilter.valueChanges.pipe(startWith(this.ownerFilter.value)),
      this.dueBeforeFilter.valueChanges.pipe(startWith(this.dueBeforeFilter.value)),
      this.sourceFilter.valueChanges.pipe(startWith(this.sourceFilter.value)),
      this.page$,
      this.refresh$
    ]).pipe(
      tap(() => { this.errorState$.next(null); this.loadingState$.next(true); }),
      switchMap(([status, criticity, owner, echeance, source, p]) =>
        this.svc.listCases(p.index, p.size, status || undefined, criticity || undefined,
                           owner || undefined,
                           CapaListComponent.enDateIso(echeance) ?? undefined,
                           this.sourcesDemandees(source)).pipe(
          catchError(err => {
            // eslint-disable-next-line no-console
            console.warn('[capa-list] listCases failed', err?.status, err?.error?.title);
            this.errorState$.next(safeErrorMessage(err, $localize`:@@common.error-loading:Erreur lors du chargement.`));
            // `return []` renverrait un observable VIDE : RxJS convertit le
            // tableau en source, donc la liste n'emettrait RIEN et la table
            // garderait les lignes precedentes sous la banniere d'erreur.
            return of(EMPTY_PAGE as unknown as CapaPage);
          }),
          finalize(() => this.loadingState$.next(false))
        )
      ),
      map(page => {
        this.totalElements = page.totalElements;
        this.names.resolve(unnamedOwners(page.content));
        return page.content;
      }),
      shareReplay({ bufferSize: 1, refCount: false }) // refCount:false : evite la boucle de teardown quand *ngIf loading masque la table
    );
  }

  /**
   * Un `Date` du calendrier devient « aaaa-mm-jj » sur ses composantes LOCALES.
   *
   * <p>Surtout pas `toISOString()`, qui repasse par UTC et recule d'un jour à
   * l'est de Greenwich : le 15 demandé partirait comme le 14, et la liste
   * perdrait les dossiers qui échoient justement ce jour-là.
   */
  static enDateIso(valeur: Date | null | undefined): string | null {
    if (!(valeur instanceof Date) || Number.isNaN(valeur.getTime())) {
      return null;
    }
    const mois = String(valeur.getMonth() + 1).padStart(2, '0');
    const jour = String(valeur.getDate()).padStart(2, '0');
    return `${valeur.getFullYear()}-${mois}-${jour}`;
  }

  /** Vide le filtre d'échéance : un calendrier ne se désélectionne pas tout seul. */
  effacerEcheance(): void {
    this.dueBeforeFilter.setValue(null);
  }

  onPage(e: PageEvent): void {
    this.pageIndex = Math.max(0, e.pageIndex);
    this.pageSize = Math.min(MAX_PAGE_SIZE, Math.max(1, e.pageSize));
    this.page$.next({ index: this.pageIndex, size: this.pageSize });
  }

  openCreate(prefill?: CapaCreatePrefill): void {
    const ref = this.dialog.open<CapaCreateDialogComponent, CapaCreateDialogData, CapaOpened>(
      CapaCreateDialogComponent, {
        autoFocus: 'first-tabbable',
        restoreFocus: true,
        panelClass: 'qos-dialog-panel',
        data: { prefill }
      });
    ref.afterClosed().subscribe(created => {
      if (created) {
        this.pageIndex = 0;
        this.page$.next({ index: 0, size: this.pageSize });
        this.refresh$.next();
      }
    });
  }

  /**
   * `/capa?nouveau=1&titre=…&ref=…&description=…` ouvre la création, préremplie.
   *
   * <p>C'est ainsi qu'un autre écran — la matrice des exigences du SMI — propose
   * « Créer une action CAPA » sans embarquer le module CAPA. Les paramètres sont
   * retirés de l'adresse aussitôt lus : recharger la page ne rouvre pas la
   * fenêtre. Rien n'est créé sans que l'utilisateur valide.
   */
  private openCreateFromLink(): void {
    const q = this.route?.snapshot.queryParamMap;
    if (q?.get('nouveau') !== '1') return;
    const texte = (cle: string, max: number) => (q.get(cle) ?? '').slice(0, max);
    const prefill: CapaCreatePrefill = {
      title: texte('titre', 255), description: texte('description', 4000), sourceRef: texte('ref', 255)
    };
    // Après la passe de détection en cours : ouvrir une fenêtre pendant
    // l'initialisation modifie la vue que cette passe vérifie (NG0100).
    queueMicrotask(() => {
      this.router.navigate([], { relativeTo: this.route, queryParams: {}, replaceUrl: true });
      this.openCreate(prefill);
    });
  }

  openCase(c: CapaCaseResponse): void {
    this.router.navigate(['/capa', c.id]);
  }

  statusBadge(s: CapaStatus): string { return 'badge badge-' + s.toLowerCase(); }

  /** Le nom du pilote, jamais son identifiant (ADR 0088). */
  ownerLabel(c: CapaCaseResponse): string { return capaOwnerLabel(c, id => this.names.get(id)); }

  /** Libellé lisible du type de dossier ; la colonne affichait l'énumération brute. */
  /**
   * Les natures réellement présentes dans le dossier, et non son type déclaré.
   *
   * <p>Un dossier est typé à son ouverture — presque toujours « Corrective ».
   * Y ajouter ensuite un endiguement ou une action préventive ne changeait rien
   * à cette colonne : le registre affichait « Corrective » devant un dossier qui
   * contenait un endiguement, et rien ne disait qu'il était là.
   *
   * <p>On lit donc les actions, dans l'ordre du traitement — on endigue, on
   * corrige, on prévient — et le type déclaré ne sert plus que de repli, pour
   * un dossier qui n'a pas encore d'action.
   */
  caseTypeLabel(c: CapaCaseResponse): string {
    const presentes = ORDRE_DES_NATURES.filter(
      nature => (c.actions ?? []).some(a => (a.actionType ?? 'CORRECTIVE') === nature));
    return presentes.length
      ? presentes.map(actionTypeLabel).join(' · ')
      : capaTypeLabel(c.type);
  }
  criticityBadge(c: CapaCriticity): string { return 'crit crit-' + c.toLowerCase(); }
  readonly criticityLabel = capaCriticityLabel;
  readonly sourceLabel = capaSourceLabel;
  /**
   * La langue de l'ECRAN, pour les mois d'une periode. Laissee a `Intl`, c'est
   * celle du NAVIGATEUR qui s'appliquait : on lisait « period of octobre 2026 ».
   */
  private readonly locale = inject(LOCALE_ID);

  /** La reference de source, lisible : voir `capaSourceRefLabel`. */
  sourceRefLabel(ref: string | undefined): string {
    return capaSourceRefLabel(ref, this.locale);
  }
}
