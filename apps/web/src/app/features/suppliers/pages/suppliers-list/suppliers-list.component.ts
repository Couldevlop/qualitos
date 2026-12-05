import { Component, OnInit } from '@angular/core';
import { catalogCodes } from '../../../../core/catalogs/catalog-overrides';
import { FormControl } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { PageEvent } from '@angular/material/paginator';
import { Router } from '@angular/router';
import { BehaviorSubject, Observable, combineLatest, of } from 'rxjs';
import { catchError, finalize, map, shareReplay, startWith, switchMap, tap } from 'rxjs/operators';

import { deferredView } from '../../../../core/rx/deferred-view';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { SuppliersService } from '../../suppliers.service';
import { SupplierPage, SupplierResponse, SupplierStatus, SupplierType } from '../../suppliers.types';
import { SuppliersCreateDialogComponent } from '../suppliers-create-dialog/suppliers-create-dialog.component';
import { searchRows } from '../../../../shared/ui/list-search/list-filter';
import { AuthzService } from '../../../../core/authz/authz.service';

const PAGE_SIZE_OPTIONS = [10, 20, 50, 100];
const MAX_PAGE_SIZE = 100;

/** Page vide emise quand le chargement echoue : vide la table et remet le compteur a zero. */
const EMPTY_PAGE = { content: [], totalElements: 0, totalPages: 0, number: 0, size: 0 };

@Component({
  selector: 'qos-suppliers-list',
  templateUrl: './suppliers-list.component.html',
  styleUrls: ['./suppliers-list.component.scss'],
  standalone: false
})
export class SuppliersListComponent implements OnInit {

  readonly displayedColumns = ['code', 'name', 'country', 'type', 'status', 'score', 'lastAuditAt'];

  readonly statuses: SupplierStatus[] = ['PROSPECT', 'APPROVED', 'CONDITIONAL', 'SUSPENDED', 'BLACKLISTED'];
  /** Les valeurs de la plateforme : le repli quand le client n'a rien réglé. */
  private readonly typesPlateforme: SupplierType[] = [
    'RAW_MATERIAL', 'COMPONENT', 'SERVICE', 'CONTRACT_MANUFACTURER',
    'SOFTWARE', 'LOGISTICS', 'OTHER'
  ];

    /** Dans l'ordre et les mots du client (ADR 0111). */
  readonly types = catalogCodes<SupplierType>('supplier-type', this.typesPlateforme);

  readonly statusFilter = new FormControl<SupplierStatus | ''>('');
  readonly typeFilter   = new FormControl<SupplierType   | ''>('');

  readonly pageSizeOptions = PAGE_SIZE_OPTIONS;
  pageIndex = 0;
  pageSize = 20;
  totalElements = 0;

  suppliers$!: Observable<SupplierResponse[]>;
  /** Lignes affichées : la page chargée, filtrée par la recherche. */
  visibleSuppliers$!: Observable<SupplierResponse[]>;
  readonly search = new FormControl('', { nonNullable: true });
  private readonly loadingState$ = new BehaviorSubject<boolean>(false);
  readonly loading$ = deferredView(this.loadingState$);
  private readonly errorState$ = new BehaviorSubject<string | null>(null);
  readonly error$ = deferredView(this.errorState$);

  private readonly refresh$ = new BehaviorSubject<void>(undefined);
  private readonly page$    = new BehaviorSubject<{ index: number; size: number }>({ index: 0, size: 20 });

  constructor(
    private readonly svc: SuppliersService,
    private readonly dialog: MatDialog,
    private readonly router: Router,
    private readonly authz: AuthzService
  ) {}

  /**
   * Vrai quand le compte a le droit de tenir le panel.
   *
   * <p>Le bouton « Nouveau fournisseur » se montrait à tout le monde, et le
   * serveur ne refusait rien : référencer un fournisseur, c'est décider à qui
   * l'on achète. Faux, le bouton ne paraît pas — plutôt qu'un 403 au clic.
   */
  peutGerer = false;

  ngOnInit(): void {
    this.authz.can('supplier.manage').subscribe(ok => (this.peutGerer = ok));
    this.suppliers$ = combineLatest([
      this.statusFilter.valueChanges.pipe(startWith(this.statusFilter.value)),
      this.typeFilter.valueChanges.pipe(startWith(this.typeFilter.value)),
      this.page$,
      this.refresh$
    ]).pipe(
      tap(() => { this.errorState$.next(null); this.loadingState$.next(true); }),
      switchMap(([status, type, p]) =>
        this.svc.list(p.index, p.size, status || undefined, type || undefined).pipe(
          catchError(err => {
            // eslint-disable-next-line no-console
            console.warn('[suppliers-list] list failed', err?.status, err?.error?.title);
            this.errorState$.next(safeErrorMessage(err, $localize`:@@common.error-loading:Erreur lors du chargement.`));
            // `return []` renverrait un observable VIDE : RxJS convertit le
            // tableau en source, donc la liste n'emettrait RIEN et la table
            // garderait les lignes precedentes sous la banniere d'erreur.
            return of(EMPTY_PAGE as unknown as SupplierPage);
          }),
          finalize(() => this.loadingState$.next(false))
        )
      ),
      map(page => {
        this.totalElements = page.totalElements;
        return page.content;
      }),
      shareReplay({ bufferSize: 1, refCount: true })
    );
    this.visibleSuppliers$ = searchRows(this.suppliers$, this.search, s => [s.code, s.name, s.countryCode, s.contactEmail]);
  }

  onPage(e: PageEvent): void {
    this.pageIndex = Math.max(0, e.pageIndex);
    this.pageSize  = Math.min(MAX_PAGE_SIZE, Math.max(1, e.pageSize));
    this.page$.next({ index: this.pageIndex, size: this.pageSize });
  }

  openCreate(): void {
    const ref = this.dialog.open(SuppliersCreateDialogComponent, {
      autoFocus: 'first-tabbable', restoreFocus: true,
      panelClass: 'qos-dialog-panel'
    });
    ref.afterClosed().subscribe(created => {
      if (created) {
        this.pageIndex = 0;
        this.page$.next({ index: 0, size: this.pageSize });
        this.refresh$.next();
      }
    });
  }

  /** Un filtre serveur est posé : la liste vide l'est peut-être à cause de lui. */
  get hasFilters(): boolean {
    return !!this.statusFilter.value || !!this.typeFilter.value;
  }

  resetFilters(): void {
    this.statusFilter.setValue('');
    this.typeFilter.setValue('');
  }

  open(s: SupplierResponse): void { this.router.navigate(['/suppliers', s.id]); }

  scoreClass(score: number, status: SupplierStatus): string {
    if (status === 'PROSPECT') return 'score score-na';
    if (score >= 85) return 'score score-good';
    if (score >= 65) return 'score score-warn';
    return 'score score-bad';
  }

  statusBadge(s: SupplierStatus): string { return 'badge badge-' + s.toLowerCase(); }
  typeBadge(t: SupplierType): string     { return 'tbadge tbadge-' + t.toLowerCase(); }
  typeLabel(t: SupplierType): string {
    return ({
      RAW_MATERIAL: $localize`:@@suppliers.type.raw-material:Matière première`,
      COMPONENT: $localize`:@@suppliers.type.component:Composant`,
      SERVICE: $localize`:@@suppliers.type.service:Service`,
      CONTRACT_MANUFACTURER: $localize`:@@suppliers.type.contract-manufacturer:Sous-traitant`,
      SOFTWARE: $localize`:@@suppliers.type.software:Logiciel`,
      LOGISTICS: $localize`:@@suppliers.type.logistics:Logistique`,
      OTHER: $localize`:@@suppliers.type.other:Autre`
    })[t];
  }
}
