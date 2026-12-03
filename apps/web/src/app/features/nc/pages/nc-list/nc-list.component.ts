import { HttpResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { FormControl } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { PageEvent } from '@angular/material/paginator';
import { ActivatedRoute, Router } from '@angular/router';
import { BehaviorSubject, Observable, combineLatest, of } from 'rxjs';
import {
  catchError, debounceTime, distinctUntilChanged, finalize, map, shareReplay, startWith, switchMap, tap
} from 'rxjs/operators';

import { AuthzService } from '../../../../core/authz/authz.service';
import { filenameFromResponse, saveBlobAs } from '../../../../core/http/file-download';
import { deferredView } from '../../../../core/rx/deferred-view';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { NcService } from '../../nc.service';
import {
  NcCategory,
  NcOrigin,
  NcPage,
  NcResponse,
  NcSeverity,
  NcStatistics,
  NcStatus,
  NC_OUVERTS,
  NcSubcategory,
  NcSubcategoryGroup
} from '../../nc.types';
import { MatSnackBar } from '@angular/material/snack-bar';

import {
  ColumnPickerDialogComponent,
  ColumnPickerDialogData
} from '../../../../shared/ui/column-picker/column-picker-dialog.component';
import { NcCreateDialogComponent } from '../nc-create-dialog/nc-create-dialog.component';
import {
  colonnesDExtraction,
  enTetesDExtraction,
  nomDuFichier,
  valeursDExtraction
} from './nc-list.export';

const PAGE_SIZE_OPTIONS = [10, 20, 50, 100];
const MAX_PAGE_SIZE = 100;

// Le type vit dans `nc.types` : la fenetre de creation groupe ses natures de
// la meme facon, et deux definitions auraient diverge.
export { NcSubcategoryGroup } from '../../nc.types';

/** Page vide emise quand le chargement echoue : vide la table et remet le compteur a zero. */
const EMPTY_PAGE = { content: [], totalElements: 0, totalPages: 0, number: 0, size: 0 };

/** Une tuile de dénombrement au-dessus de la liste. */
export interface NcTile {
  label: string;
  value: number;
  tone: 'neutral' | 'info' | 'warn' | 'success' | 'danger';
  /** Statut filtré au clic ; `''` remet la liste à plat (tuile « Total »). */
  status: NcStatus | '';
}
/**
 * Le temps de frappe avant qu'une recherche parte au serveur.
 *
 * <p>Sans ce délai, chaque lettre tapée serait une requête : saisir une
 * référence en amènerait une dizaine, dont une seule compte.
 */
const RECHERCHE_DELAI_MS = 300;

@Component({
  selector: 'qos-nc-list',
  templateUrl: './nc-list.component.html',
  styleUrls: ['./nc-list.component.scss'],
  standalone: false
})
export class NcListComponent implements OnInit {

  // `createdAt` et non `detectedAt` en dernière colonne : la date de détection
  // est saisie à la main et se corrige, celle de création est celle du
  // registre. C'est elle qui ordonne la liste, et une colonne qui n'est pas
  // celle du tri se lit comme un tri cassé.
  // ASSIGNEE DANS LE CONSTRUCTEUR, et non ici : `origin` se lit sur la route et
  // n'est connue qu'une fois le constructeur entre. Un initialiseur de champ la
  // verrait encore nulle, donc la colonne du client ne paraitrait jamais.
  displayedColumns: string[] = [];

  private static colonnes(origin: NcOrigin | null): string[] {
    return [
      'reference', 'title',
      // Le client se lit juste apres l'intitule : sur une reclamation, c'est
      // avec lui qu'on identifie le dossier dont on parle.
      ...(origin === 'EXTERNAL' ? ['customerName'] : []),
      'category', 'severity', 'status', 'reporter', 'createdAt'
    ];
  }
  readonly statusFilter = new FormControl<NcStatus | ''>('');
  readonly severityFilter = new FormControl<NcSeverity | ''>('');
  readonly categoryFilter = new FormControl<NcCategory | ''>('');
  /** La nature fine de l'écart : le filtre qui dit « lesquelles exactement ». */
  readonly subcategoryFilter = new FormControl<string>('', { nonNullable: true });

  /** Le catalogue des natures, pour le filtre et pour traduire la colonne. */
  subcategories: NcSubcategory[] = [];

  /**
   * Statuts proposés au filtre : l'ensemble de CE QUI COURT, puis les issues.
   *
   * <p>`OPEN` y désigne les quatre statuts d'un écart encore en jeu
   * ({@link NC_OUVERTS}) — ouvert, en analyse, action définie, résolu — et non
   * le seul premier d'entre eux. Un écart ne quitte pas le travail en cours
   * parce qu'on vient d'y définir une action : il disparaissait pourtant de la
   * liste des ouvertes à cet instant précis, c'est-à-dire au moment où il
   * commence à mériter un suivi.
   *
   * <p>Résolu en fait partie, et c'est le cas qui tranche : un écart résolu
   * attend encore sa vérification d'efficacité et sa clôture. Le ranger avec
   * les dossiers terminés laisserait ce travail sans liste où le retrouver.
   *
   * <p>Le serveur, lui, accepte toujours les six, un ou plusieurs à la fois :
   * le filtre restreint ce qu'on PROPOSE, il ne retire rien à ce qu'on peut
   * demander.
   */
  readonly statuses: NcStatus[] = ['OPEN', 'CLOSED', 'CANCELLED', 'REJECTED'];

  /**
   * Ce que le filtre demande vraiment au serveur.
   *
   * <p>Un seul endroit traduit « ouvertes » en ses quatre statuts, et c'est
   * celui-ci : la tuile s'en sert pour son compte, la requête pour son filtre.
   */
  /**
   * EXTRAIRE LE REGISTRE FILTRE, colonnes au choix.
   *
   * <p>Deux temps : on choisit les colonnes, puis on extrait. Le premier est
   * une fenetre, parce que ce qu'on veut dans le fichier depend de qui va le
   * lire -- un client veut la reference, le lot et la date, la direction veut
   * la gravite et les delais.
   *
   * <p>LES MOTS PARTENT AVEC LA DEMANDE. Le serveur n'a aucune chaine de
   * traduction : il ecrit en en-tete exactement les libelles qu'on lui donne,
   * et traduit les valeurs codees par la table qu'on lui envoie. C'est ce qui
   * rend le classeur lisible dans les six langues de l'application sans qu'un
   * seul mot soit fige cote serveur.
   */
  extraireEnXls(): void {
    const colonnes = colonnesDExtraction();
    const data: ColumnPickerDialogData = {
      title: $localize`:@@nc.export.title:Colonnes à extraire`,
      // L'INDICE VIENT D'ICI : la fenetre sert aussi les ecarts fournisseurs,
      // et une phrase sur « le registre des ecarts » y serait fausse.
      hint: $localize`:@@nc.export.hint:L'extraction porte sur les écarts que la liste montre en ce moment, filtres compris — et non sur tout le registre.`,
      columns: colonnes
    };
    this.dialog.open(ColumnPickerDialogComponent, { data, width: '560px' })
      .afterClosed()
      .subscribe((choisies: string[] | undefined) => {
        if (choisies?.length) {
          this.lancerExtraction(colonnes, choisies);
        }
      });
  }

  private lancerExtraction(colonnes: ReturnType<typeof colonnesDExtraction>, choisies: string[]): void {
    if (this.extraction) { return; }
    this.extraction = true;
    const externe = this.origin === 'EXTERNAL';
    const nom = nomDuFichier(externe
      ? $localize`:@@nc.export.file-external:reclamations`
      : $localize`:@@nc.export.file-internal:non-conformites`);
    this.svc.exportNcsXlsx({
      columns: choisies,
      // TOUS les en-tetes, pas seulement ceux des colonnes cochees : la table
      // est petite, et le serveur n'y prend que ce dont il a besoin. Filtrer
      // ici aurait fait sortir une colonne sous son code le jour ou les deux
      // listes se desynchronisent.
      headers: enTetesDExtraction(colonnes),
      values: valeursDExtraction(),
      sheetName: externe
        ? $localize`:@@nc.export.sheet-external:Réclamations`
        : $localize`:@@nc.export.sheet-internal:Non-conformités`,
      fileName: nom
    }, {
      // LES MEMES FILTRES QUE LA LISTE : le bouton est pose au-dessus d'elle.
      status: this.statutsDemandes(this.statusFilter.value),
      severity: this.severityFilter.value || undefined,
      category: this.categoryFilter.value || undefined,
      subcategoryCode: this.subcategoryFilter.value || undefined,
      origin: this.origin ?? undefined,
      q: (this.search.value ?? '').trim() || undefined
    }).pipe(finalize(() => { this.extraction = false; }))
      .subscribe({
        next: reponse => {
          // L'utilitaire PARTAGE, et non un second telechargement maison : le
          // nom fait foi par `Content-Disposition`, et l'URL temporaire est
          // liberee aussitot. A defaut d'en-tete, on retombe sur le nom qu'on
          // a nous-meme propose -- jamais sur un « export.xlsx » anonyme.
          saveBlobAs(reponse.body ?? new Blob(), filenameFromResponse(reponse) ?? nom);
        },
        error: err => this.snack.open(
          safeErrorMessage(err, $localize`:@@nc.export.failed:Extraction impossible.`),
          $localize`:@@common.ok:OK`, { duration: 6000 })
      });
  }

  private statutsDemandes(choix: NcStatus | '' | null): NcStatus | readonly NcStatus[] | undefined {
    if (!choix) {
      return undefined;
    }
    return choix === 'OPEN' ? NC_OUVERTS : choix;
  }
  /**
   * Une extraction en cours : le bouton s'eteint.
   *
   * <p>Un double clic lancerait deux classeurs, donc deux lectures de tout le
   * registre filtre -- et le navigateur enregistrerait deux fichiers.
   */
  extraction = false;

  /**
   * Le droit de lire TOUT le registre -- celui que le serveur exige pour
   * extraire.
   *
   * <p>Sans ce garde-fou, qui ne voit que ses propres declarations se voyait
   * offrir un bouton qui rend 403 : une porte peinte sur un mur. La portee
   * reduite est deja annoncee juste en dessous par l'encart de portee.
   */
  readonly peutToutVoir$ = this.authz.can('nc.view.all');

  readonly severities: NcSeverity[] = ['MINOR', 'MAJOR', 'CRITICAL'];
  readonly categories: NcCategory[] = ['PRODUCT', 'PROCESS', 'DOCUMENTATION', 'SUPPLIER', 'SAFETY', 'ENVIRONMENT', 'OTHER'];

  readonly pageSizeOptions = PAGE_SIZE_OPTIONS;

  /** Les natures proposées au filtre : celles de la catégorie choisie, sinon toutes. */
  get subcategoryChoices(): NcSubcategory[] {
    const category = this.categoryFilter.value;
    return category ? this.subcategories.filter(s => s.category === category) : this.subcategories;
  }

  /**
   * Les mêmes natures, RANGÉES SOUS LEUR CATÉGORIE.
   *
   * <p>Sans catégorie choisie, le filtre déroulait la soixantaine de natures
   * d'une seule coulée : « Étalonnage périmé » et « Procédure obsolète » s'y
   * suivaient sans que rien ne dise qu'elles relèvent de deux familles. Les
   * grouper rend la catégorie lisible au moment du choix — c'est elle qui donne
   * son sens à la nature.
   *
   * <p>L'ordre des catégories est celui de {@link categories}, et non l'ordre
   * d'arrivée du catalogue : le client peut retirer ou ajouter des natures, pas
   * réordonner les familles. Une catégorie sans nature n'apparaît pas.
   */
  get subcategoryGroups(): NcSubcategoryGroup[] {
    const catalogue = this.subcategories;
    const category = this.categoryFilter.value ?? '';
    // MEMOISATION OBLIGATOIRE, et non une commodite : `mat-select` instancie
    // ses options des le rendu, et `*ngFor` les suit par IDENTITE d'objet.
    // Un getter qui fabrique un nouveau groupe a chaque appel fait donc
    // detruire puis recreer toutes les options a chaque passe de detection ;
    // chaque creation d'option previent le select, qui demande une nouvelle
    // passe -- l'ecran se figeait, moteur bloque, sur un ecran blanc (les
    // natures, elles, sont les memes objets : les lister a plat ne bouclait
    // pas). On recalcule donc uniquement quand le catalogue ou la categorie
    // choisie change.
    if (this.groupesCache && this.groupesPour.catalogue === catalogue
        && this.groupesPour.category === category) {
      return this.groupesCache;
    }
    const choix = category ? catalogue.filter(s => s.category === category) : catalogue;
    this.groupesCache = this.categories
      .map(cat => ({ category: cat, subcategories: choix.filter(s => s.category === cat) }))
      .filter(g => g.subcategories.length > 0);
    this.groupesPour = { catalogue, category };
    return this.groupesCache;
  }

  private groupesCache: NcSubcategoryGroup[] | null = null;
  private groupesPour: { catalogue: NcSubcategory[]; category: NcCategory | '' } =
    { catalogue: [], category: '' };

  /** Le libellé d'une nature ; son code si le client l'a retirée de son catalogue. */
  subcategoryLabel(code: string | undefined): string {
    if (!code) return '—';
    return this.subcategories.find(s => s.code === code)?.label ?? code;
  }

  pageIndex = 0;
  pageSize = 20;
  totalElements = 0;

  ncs$!: Observable<NcResponse[]>;
  /** Lignes affichées : la page chargée, filtrée par la recherche. */
  visibleNcs$!: Observable<NcResponse[]>;
  readonly search = new FormControl('', { nonNullable: true });
  private readonly loadingState$ = new BehaviorSubject<boolean>(false);
  readonly loading$ = deferredView(this.loadingState$);
  private readonly errorState$ = new BehaviorSubject<string | null>(null);
  readonly error$ = deferredView(this.errorState$);

  // `page$` amorce à lui seul le combineLatest et rejoue à chaque rechargement
  // voulu : un second sujet « refresh » ferait partir DEUX requêtes pour une
  // déclaration (course entre les deux réponses, la plus ancienne pouvant gagner).
  private readonly page$ = new BehaviorSubject<{ index: number; size: number }>({ index: 0, size: 20 });

  /**
   * Origine consultée, portée par la ROUTE (`/nc/interne`, `/nc/externe`) et non
   * par un filtre de l'écran : deux entrées de navigation qui mèneraient au même
   * endroit dès qu'on touche à un menu déroulant n'auraient aucun sens. Absente
   * sur l'entrée historique `/nc`, qui continue de tout montrer.
   */
  readonly origin: NcOrigin | null = null;

  constructor(
    private readonly svc: NcService,
    private readonly dialog: MatDialog,
    private readonly router: Router,
    private readonly snack: MatSnackBar,
    private readonly authz: AuthzService,
    route: ActivatedRoute
  ) {
    const declared = route.snapshot.data['origin'];
    this.origin = declared === 'INTERNAL' || declared === 'EXTERNAL' ? declared : null;
    this.displayedColumns = NcListComponent.colonnes(this.origin);
  }

  /** Titre de l'écran : il doit dire laquelle des deux listes on regarde. */
  get pageTitle(): string {
    if (this.origin === 'INTERNAL') {
      return $localize`:@@nc.list.title-internal:Non-conformités internes`;
    }
    if (this.origin === 'EXTERNAL') {
      return $localize`:@@nc.list.title-external:Non-conformités externes (Réclamations)`;
    }
    return $localize`:@@nc.list.title:Non-conformités`;
  }

  get pageSubtitle(): string {
    if (this.origin === 'INTERNAL') {
      return $localize`:@@nc.list.subtitle-internal:Écarts détectés par l'organisation elle-même : autocontrôle, audit interne, revue.`;
    }
    if (this.origin === 'EXTERNAL') {
      return $localize`:@@nc.list.subtitle-external:Écarts signalés du dehors : client, fournisseur, autorité, organisme certificateur.`;
    }
    return $localize`:@@nc.list.subtitle:Saisie terrain, analyse de cause racine, résolution et escalade CAPA — traçables de bout en bout.`;
  }

  /**
   * Dénombrements par statut, dans le périmètre de l'écran.
   *
   * <p>Rechargés à chaque déclaration : une NC créée doit se voir aussitôt
   * dans les tuiles, sans quoi le chiffre dément le tableau juste en dessous.
   */
  tiles$!: Observable<NcTile[]>;
  private readonly statsReload$ = new BehaviorSubject<void>(undefined);

  ngOnInit(): void {
    // Le catalogue sert le filtre et la traduction de la colonne : son absence
    // n'empêche pas de lire la liste, elle laisse seulement voir les codes.
    this.svc.subcategories().pipe(catchError(() => of({ entries: [] as NcSubcategory[], defaults: true })))
      .subscribe(c => (this.subcategories = c.entries));

    // Changer de catégorie efface la nature : une nature d'une autre catégorie
    // ne ramènerait jamais rien.
    this.categoryFilter.valueChanges.subscribe(() => {
      if (this.subcategoryFilter.value) this.subcategoryFilter.setValue('');
    });

    // Les tuiles vivent hors du flux de la liste : les filtres n'ont pas à les
    // recalculer (un dénombrement filtré par lui-même ne dirait plus rien), mais
    // une déclaration, si.
    this.tiles$ = this.statsReload$.pipe(
      switchMap(() => this.svc.statistics(this.origin ?? undefined).pipe(
        catchError(() => of(null))          // les tuiles s'effacent, la liste reste
      )),
      map(s => s ? this.toTiles(s) : []),
      // `refCount: false` : le bloc des tuiles est sous un `*ngIf`, donc le
      // tuyau async s'y désabonne et s'y réabonne au gré des rendus. Avec un
      // comptage de références, chaque réabonnement relançait la requête —
      // le serveur recomptait les NC pour un affichage qui n'avait pas changé.
      // Sans comptage, la dernière valeur est rejouée et l'appel reste unique.
      shareReplay({ bufferSize: 1, refCount: false })
    );

    this.ncs$ = combineLatest([
      this.statusFilter.valueChanges.pipe(startWith(this.statusFilter.value)),
      this.severityFilter.valueChanges.pipe(startWith(this.severityFilter.value)),
      this.categoryFilter.valueChanges.pipe(startWith(this.categoryFilter.value)),
      this.subcategoryFilter.valueChanges.pipe(startWith(this.subcategoryFilter.value)),
      // La recherche compte comme un filtre, et part donc au serveur.
      // `debounceTime` : sans lui, chaque frappe serait une requête.
      // `distinctUntilChanged` : revenir au même texte ne redemande rien.
      this.search.valueChanges.pipe(
        debounceTime(RECHERCHE_DELAI_MS),
        map(v => (v ?? '').trim()),
        distinctUntilChanged(),
        startWith((this.search.value ?? '').trim()),
        tap(() => { this.pageIndex = 0; })),
      this.page$
    ]).pipe(
      tap(() => { this.errorState$.next(null); this.loadingState$.next(true); }),
      switchMap(([status, severity, category, subcategoryCode, recherche, p]) =>
        this.svc.listNcs(recherche ? 0 : p.index, p.size, {
          status: this.statutsDemandes(status),
          severity: severity || undefined,
          category: category || undefined,
          subcategoryCode: subcategoryCode || undefined,
          origin: this.origin ?? undefined,
          q: recherche || undefined
        }).pipe(
          catchError(err => {
            // eslint-disable-next-line no-console
            console.warn('[nc-list] listNcs failed', err?.status, err?.error?.title);
            this.errorState$.next(safeErrorMessage(err, $localize`:@@common.error-loading:Erreur lors du chargement.`));
            // `return []` renverrait un observable VIDE : RxJS convertit le
            // tableau en source, donc la liste n'emettrait RIEN et la table
            // garderait les lignes precedentes sous la banniere d'erreur.
            return of(EMPTY_PAGE as unknown as NcPage);
          }),
          finalize(() => this.loadingState$.next(false))
        )
      ),
      map(page => {
        this.totalElements = page.totalElements;
        return page.content;
      }),
      shareReplay({ bufferSize: 1, refCount: false }) // refCount:false : evite la boucle de teardown quand *ngIf loading masque la table
    );
    // La liste reçue est déjà celle qu'on cherche : plus de second tamis en
    // Java­Script par-dessus, qui ne voyait que la page affichée.
    this.visibleNcs$ = this.ncs$;
  }

  onPage(e: PageEvent): void {
    this.pageIndex = Math.max(0, e.pageIndex);
    this.pageSize = Math.min(MAX_PAGE_SIZE, Math.max(1, e.pageSize));
    this.page$.next({ index: this.pageIndex, size: this.pageSize });
  }

  openCreate(): void {
    const ref = this.dialog.open(NcCreateDialogComponent, {
      autoFocus: 'first-tabbable',
      restoreFocus: true,
      panelClass: 'qos-dialog-panel',
      // L'origine de la LISTE suit la déclaration. Sans elle, le dialogue
      // n'envoyait aucune origine et le serveur retombait sur son défaut
      // INTERNAL : une non-conformité déclarée depuis l'écran « externes »
      // atterrissait dans le tableau des internes, donc hors de la liste d'où
      // on venait de la créer — elle semblait s'être perdue.
      //
      // `undefined` sur l'entrée historique `/nc`, qui montre les deux : là,
      // aucune origine n'est impliquée par l'écran, et c'est au serveur de
      // trancher.
      data: { origin: this.origin ?? undefined }
    });
    ref.afterClosed().subscribe(created => {
      if (created) {
        this.pageIndex = 0;
        this.page$.next({ index: 0, size: this.pageSize });
        this.statsReload$.next();   // sinon les tuiles démentiraient le tableau
      }
    });
  }

  openNc(n: NcResponse): void {
    if (n.pendingSync) return;
    this.router.navigate(['/nc', n.id]);
  }

  statusBadgeClass(status: NcStatus): string {
    return 'badge badge-' + status.toLowerCase();
  }

  severityBadgeClass(severity: NcSeverity): string {
    return 'sev sev-' + severity.toLowerCase();
  }

  /**
   * Filtre la liste sur le statut d'une tuile, ou remet à plat si on reclique.
   *
   * <p>Un nombre qu'on ne peut pas ouvrir oblige à retrouver à la main les
   * lignes qu'il désigne : la tuile est le chemin le plus court entre le
   * constat et la liste.
   */
  filterByStatus(status: NcStatus | ''): void {
    this.statusFilter.setValue(this.statusFilter.value === status ? '' : status);
  }

  trackByTile(_index: number, tile: NcTile): string {
    return tile.label;
  }

  /**
   * Les tuiles, dans l'ordre du cycle de vie d'un écart.
   *
   * <p>« Annulée » n'apparaît que sur les écarts signalés du dehors : on
   * n'annule pas un constat qu'on a fait soi-même, on le résout ou on le clôt.
   * La tuile serait donc à zéro à perpétuité sur l'écran interne — un chiffre
   * qui n'apprend rien occupe une place qui compte.
   */
  private toTiles(s: NcStatistics): NcTile[] {
    const tuiles: NcTile[] = [
      { label: $localize`:@@nc.list.tile-total:Total`, value: s.total, tone: 'neutral', status: '' },
      // LE CHIFFRE COMPTE CE QUE LA TUILE OUVRE. Elle affichait le seul
      // statut OPEN tout en filtrant, au clic, sur les quatre : le nombre
      // annonce ne correspondait pas aux lignes obtenues, et c'est la tuile
      // qu'on croyait fausse.
      { label: $localize`:@@nc.list.tile-open:Ouvertes`,
        value: s.open + s.underAnalysis + s.actionDefined + s.resolved,
        tone: 'info', status: 'OPEN' },
      { label: $localize`:@@nc.list.tile-analysis:En analyse`, value: s.underAnalysis, tone: 'warn', status: 'UNDER_ANALYSIS' },
      { label: $localize`:@@nc.list.tile-action:Action définie`, value: s.actionDefined, tone: 'warn', status: 'ACTION_DEFINED' },
      { label: $localize`:@@nc.list.tile-closed:Clôturées`, value: s.closed, tone: 'success', status: 'CLOSED' }
    ];
    if (this.origin !== 'INTERNAL') {
      tuiles.push({ label: $localize`:@@nc.list.tile-cancelled:Annulées`, value: s.cancelled, tone: 'danger', status: 'CANCELLED' });
      // « Rejetées » n'a de sens que sur l'externe : on ne rejette pas un constat
      // qu'on a fait soi-même, on le résout, on le clôt ou on l'annule.
      tuiles.push({ label: $localize`:@@nc.list.tile-rejected:Rejetées`, value: s.rejected, tone: 'danger', status: 'REJECTED' });
    }
    return tuiles;
  }
}
