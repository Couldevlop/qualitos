import { Component, Inject, OnInit, Optional } from '@angular/core';
import { catalogCodes } from '../../../../core/catalogs/catalog-overrides';
import { FormBuilder, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { from, Observable, of } from 'rxjs';
import { catchError, concatMap, finalize, map, switchMap, tap, toArray } from 'rxjs/operators';

import { AuthService } from '../../../../core/auth/auth.service';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { FmeaService } from '../../../fmea/fmea.service';
import { FmeaItemResponse } from '../../../fmea/fmea.types';
import { ProductsService } from '../../../products/products.service';
import { FailureModeSuggestion, ProductResponse } from '../../../products/products.types';
import { NcService } from '../../nc.service';
import {
  NcRecurrenceSummaryDialogComponent
} from '../nc-recurrence-summary-dialog/nc-recurrence-summary-dialog.component';
import { TeamMemberRef } from '../../../../shared/user-picker/user-team-picker.component';
import {
  NC_MAX_TEAM_MEMBERS, NcCategory, NcOrigin, NcResponse, NcSeverity, NcSubcategory,
  NcSubcategoryGroup,
  SimilarNcRow
} from '../../nc.types';

/**
 * Ce que la liste appelante transmet au dialogue.
 *
 * <p>`origin` porte l'origine de la LISTE d'où l'on déclare. Sans elle, le
 * dialogue n'envoyait aucune origine et le serveur retombait sur INTERNAL :
 * une non-conformité déclarée depuis l'écran « externes » atterrissait dans le
 * tableau des internes, et n'était plus jamais visible là où on l'avait créée.
 */
export interface NcCreateDialogData {
  origin?: NcOrigin;
}

/** Une suggestion, enrichie de l'intitulé du mode de défaillance qu'elle désigne. */
export interface FailureModeChoice {
  fmeaItemId: string;
  label: string;
  matchedTerms: string;
}

@Component({
  selector: 'qos-nc-create-dialog',
  templateUrl: './nc-create-dialog.component.html',
  styleUrls: ['./nc-create-dialog.component.scss'],
  standalone: false
})
export class NcCreateDialogComponent implements OnInit {

  /**
   * Valeur du choix « aucun mode ne correspond ». Une valeur explicite, et non
   * l'absence de valeur : c'est elle qui déclenchera la proposition de créer une
   * ligne de PFMEA, alors qu'un champ laissé vide ne dit rien du tout.
   */
  static readonly NO_FAILURE_MODE = 'NONE';
  readonly noFailureMode = NcCreateDialogComponent.NO_FAILURE_MODE;

  submitting = false;
  locating = false;
  suggesting = false;

  /**
   * Origine de la liste d'où la déclaration part, transmise au serveur telle
   * quelle. `undefined` sur l'entrée `/nc` : le serveur décide alors.
   */
  readonly origin?: NcOrigin;

  products: ProductResponse[] = [];
  suggestions: FailureModeChoice[] = [];

  /** Les valeurs de la plateforme : le repli quand le client n'a rien réglé. */
  private readonly categoriesPlateforme: NcCategory[] =
    ['PRODUCT', 'PROCESS', 'DOCUMENTATION', 'SUPPLIER', 'SAFETY', 'ENVIRONMENT', 'OTHER'];

  /** Dans l'ordre du client (ADR 0111) ; les libellés suivent par `ncCategoryLabel`. */
  readonly categories = catalogCodes<NcCategory>('nc-category', this.categoriesPlateforme);
  readonly severities: NcSeverity[] = ['MINOR', 'MAJOR', 'CRITICAL'];

  /** Le catalogue des natures d'écart du client ; vide si le serveur ne répond pas. */
  subcategories: NcSubcategory[] = [];

  /**
   * Photos choisies AVANT que la NC existe : elles ne partent qu'après la
   * création, le serveur classant une photo sous une NC identifiée.
   */
  photos: File[] = [];

  /** Photos déjà déposées, pour dire où en est l'envoi. */
  uploaded = 0;

  /** Mêmes limites que le serveur (NcPhotoService) : 10 Mo, JPEG/PNG/WebP/HEIC. */
  readonly maxPhotoBytes = 10 * 1024 * 1024;
  readonly maxPhotos = 10;
  readonly acceptedPhotoTypes = 'image/jpeg,image/png,image/webp,image/heic';

  /**
   * Catégorie et sévérité partent vides : une valeur pré-remplie (« Majeure »)
   * était validée sans être lue, et faussait la criticité des NC déclarées.
   */
  readonly form = this.fb.nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(255)]],
    category: [null as NcCategory | null, [Validators.required]],
    severity: [null as NcSeverity | null, [Validators.required]],
    zone: ['', [Validators.maxLength(255)]],
    // Obligatoire : un titre seul ne dit ni ce qui a été constaté, ni où, ni
    // ce que ça a produit — l'analyse de cause racine partirait de rien.
    description: ['', [Validators.required]],
    geoLat: [null as number | null],
    geoLng: [null as number | null],
    productId: [''],
    /**
     * La NATURE de l'écart, choisie dans sa famille.
     *
     * <p>Deux champs et non un : la famille se choisit d'abord, et la nature
     * ne propose alors que ce qui en relève. La liste unique groupée par
     * familles a été essayée — une question au lieu de deux — puis écartée en
     * recette : soixante lignes groupées se parcourent toujours sur plusieurs
     * écrans de défilement, et les titres de famille se lisent mal au milieu
     * des options. Le filtre préalable ramène la liste à ce qu'on embrasse
     * d'un regard, ce qu'aucun groupement ne fait.
     */
    subcategoryCode: ['', [Validators.required]],
    /**
     * Le jour où le produit de CE nouvel écart a été fabriqué.
     *
     * <p>Pas de `Validators.required` fixe : la date n'est exigée QUE si une
     * récidive est reconnue, et l'exigence se pose donc à la volée (voir
     * {@link basculerRecidive}). La mettre obligatoire d'office aurait bloqué
     * la saisie d'un écart qui n'a rien d'une reprise -- et la plupart n'en
     * sont pas.
     */
    manufacturedOn: [null as Date | null],
    /** Le lot ou l'ordre de fabrication, s'il est connu. */
    batchNumber: ['', [Validators.maxLength(100)]],
    /** '' = pas encore répondu, 'NONE' = aucun mode, sinon l'identifiant de la ligne. */
    failureMode: [''],
    /**
     * L'équipe qui prend l'écart en charge — le D1 du 8D, nommé une fois pour
     * toutes à l'ouverture plutôt que retapé dans le rapport.
     *
     * <p>Au moins une personne, comme le serveur l'exige. Le déclarant y est
     * posé d'office en tête : il est celui qui sait ce qu'il a constaté, et il
     * peut se retirer s'il ne suit pas l'écart.
     */
    teamMembers: [[] as TeamMemberRef[], [Validators.required]]
  });

  readonly maxTeamMembers = NC_MAX_TEAM_MEMBERS;

  constructor(
    private readonly fb: FormBuilder,
    private readonly nc: NcService,
    private readonly auth: AuthService,
    private readonly snack: MatSnackBar,
    private readonly productsService: ProductsService,
    private readonly fmea: FmeaService,
    private readonly dialog: MatDialog,
    private readonly dialogRef: MatDialogRef<NcCreateDialogComponent, NcResponse>,
    @Optional() @Inject(MAT_DIALOG_DATA) data?: NcCreateDialogData
  ) {
    // `@Optional()` : le dialogue reste ouvrable sans donnée (entrée `/nc`,
    // qui montre les deux origines). L'origine est alors laissée au serveur,
    // qui applique son défaut INTERNAL.
    this.origin = data?.origin;
  }

  /**
   * Ce qui empêche de déclarer, nommé plutôt que laissé à deviner.
   *
   * <p>Le formulaire a quatre champs obligatoires sans valeur par défaut :
   * on peut donc dire LEQUEL manque, ce qui vaut mieux qu'un « des champs
   * obligatoires restent à renseigner » que l'utilisateur devrait traduire en
   * parcourant l'écran. Les erreurs des champs jamais touchés ne s'affichant
   * pas, c'est souvent la seule indication à l'écran.
   */
  get blockedReason(): string | undefined {
    if (this.form.controls.title.invalid) {
      return $localize`:@@nc.create.blocked-title:Renseignez le titre pour pouvoir déclarer.`;
    }
    if (this.form.controls.description.invalid) {
      return $localize`:@@nc.create.blocked-description:Renseignez la description pour pouvoir déclarer.`;
    }
    // La NATURE, et non la famille : celle-ci se déduit de celle-là et n'est
    // plus un champ. Nommer un champ absent ferait chercher ce qui n'est pas à
    // l'écran.
    if (this.form.controls.subcategoryCode.invalid || this.form.controls.category.invalid) {
      return $localize`:@@nc.create.blocked-nature:Choisissez la nature de l'écart pour pouvoir déclarer.`;
    }
    if (this.form.controls.severity.invalid) {
      return $localize`:@@nc.create.blocked-severity:Choisissez la sévérité pour pouvoir déclarer.`;
    }
    if (this.form.controls.teamMembers.invalid) {
      return $localize`:@@nc.create.blocked-team:Nommez au moins une personne dans l'équipe en charge.`;
    }
    return undefined;   // repli générique du gabarit
  }

  ngOnInit(): void {
    // Le déclarant en tête de l'équipe : c'est lui qui a constaté l'écart, et
    // une équipe pré-remplie se corrige, tandis qu'un champ vide se saute.
    const moi = this.auth.snapshot();
    if (moi?.userId) {
      this.form.patchValue({
        teamMembers: [{ accountId: moi.userId, displayName: moi.displayName || moi.userId }]
      });
    }
    // Le référentiel produit est une aide à la saisie : son indisponibilité ne
    // doit pas empêcher de déclarer un défaut constaté au poste.
    this.productsService.list().pipe(catchError(() => of([] as ProductResponse[])))
      .subscribe(products => (this.products = products));
    // Comme le référentiel produit : une aide au classement, pas un préalable.
    // Son indisponibilité ne doit pas empêcher de déclarer un écart constaté.
    this.nc.subcategories().pipe(catchError(() => of({ entries: [] as NcSubcategory[], defaults: true })))
      .subscribe(c => {
        this.subcategories = c.entries;
      });
  }

  /**
   * Les familles qui ont au moins une nature au catalogue.
   *
   * <p>Une famille vide ouvrirait une liste vide : l'offrir au choix, c'est
   * promettre une question dont la réponse n'existe pas. L'ordre est celui du
   * client (ADR 0111), et une nature dont la famille n'est plus au catalogue
   * garde la sienne en queue plutôt que de disparaître — un écart ne se
   * classe pas moins bien parce qu'un réglage a changé.
   */
  get categoryChoices(): string[] {
    const ordre = [...this.categories];
    this.subcategories.forEach(s => {
      if (!ordre.includes(s.category)) {
        ordre.push(s.category);
      }
    });
    const cle = ordre.join('|') + '#' + this.subcategories.map(s => s.code).join(',');
    if (this.famillesCache && this.famillesCache.cle === cle) {
      return this.famillesCache.familles;
    }
    const familles = ordre.filter(c => this.subcategories.some(s => s.category === c));
    this.famillesCache = { cle, familles };
    return familles;
  }

  /**
   * Les natures de la famille choisie, et elles seules.
   *
   * <p>Mémoisé par CONTENU, comme les familles : un getter qui refabriquerait
   * ses objets à chaque passe de détection ferait détruire et recréer les
   * options du {@code mat-select}, et la page se figerait. Le défaut a déjà
   * été payé sur le registre des écarts.
   */
  get subcategoryChoices(): NcSubcategory[] {
    const famille = this.form.getRawValue().category;
    const cle = famille + '#' + this.subcategories.map(s => s.code).join(',');
    if (this.naturesCache && this.naturesCache.cle === cle) {
      return this.naturesCache.natures;
    }
    const natures = famille ? this.subcategories.filter(s => s.category === famille) : [];
    this.naturesCache = { cle, natures };
    return natures;
  }

  // ---------- Récidive déclarée à la saisie ----------

  /** Les écarts antérieurs proposés, sur le classement courant. */
  similaires: SimilarNcRow[] = [];

  /** Ceux que le déclarant a reconnus. */
  readonly reconnus = new Set<string>();

  cherchantSimilaires = false;

  /** Le lot ne se demande qu'à qui en a un : le bouton le fait apparaître. */
  lotDemande = false;

  /**
   * Le classement de la dernière recherche, pour ne pas la refaire à
   * l'identique : ce point est appelé à chaque frappe dans le formulaire.
   */
  private dernierClassement: string | null = null;

    private famillesCache: { cle: string; familles: string[] } | null = null;
  private naturesCache: { cle: string; natures: NcSubcategory[] } | null = null;

  /**
   * Changer de famille efface la nature retenue.
   *
   * <p>Sans cela, le formulaire garderait une nature absente de la nouvelle
   * liste : l'écran afficherait une famille et partirait avec la nature d'une
   * autre, sans que personne ne puisse le voir.
   */
  onCategoryChange(): void {
    this.form.patchValue({ subcategoryCode: '' });
    // Changer de famille invalide la nature, donc le classement : les candidats
    // proposes ne repondent plus a la question posee et doivent partir.
    this.oublierLesSimilaires();
  }

  /**
   * Recherche les écarts antérieurs de même classement.
   *
   * <p>Appelée à chaque choix de catégorie, de nature ou de produit. Un
   * classement incomplet ne cherche RIEN : la question n'a de réponse qu'une
   * fois les trois posés, et c'est trois appels évités sur quatre.
   */
  chercherSimilaires(): void {
    const { category, subcategoryCode, productId } = this.form.getRawValue();
    const classement = [category, subcategoryCode, productId].join('#');
    if (!category || !subcategoryCode || !productId) {
      this.oublierLesSimilaires();
      return;
    }
    // Le meme classement ne se redemande pas : rouvrir le selecteur de produit
    // sur le meme produit relancait l'appel pour rien.
    if (classement === this.dernierClassement) {
      return;
    }
    this.dernierClassement = classement;
    this.cherchantSimilaires = true;
    this.nc
      .similarNcs(category, subcategoryCode, productId)
      .pipe(finalize(() => (this.cherchantSimilaires = false)))
      .subscribe({
        next: lignes => {
          // UNE REPONSE TARDIVE NE S'APPLIQUE PAS A UN AUTRE CLASSEMENT : la
          // reponse lente d'une recherche abandonnee ecrasait la liste de la
          // recherche en cours, et proposait les ecarts d'une autre nature.
          if (classement !== this.dernierClassement) {
            return;
          }
          this.similaires = lignes;
          // CE QUI N'EST PLUS PROPOSE NE RESTE PAS RECONNU : sans cela, un
          // ecart coche puis sorti de la liste par un changement de classement
          // serait parti en lien sans que personne ne le voie plus a l'ecran.
          const proposes = new Set(lignes.map(l => l.id));
          [...this.reconnus].filter(id => !proposes.has(id))
            .forEach(id => this.reconnus.delete(id));
          this.appliquerExigenceDeDate();
        },
        error: () => this.oublierLesSimilaires()
      });
  }

  private oublierLesSimilaires(): void {
    this.dernierClassement = null;
    this.similaires = [];
    this.reconnus.clear();
    // Le lot repart avec la question : laisser le champ ouvert sur un ecart
    // qui n'est plus une reprise aurait fait saisir un lot que rien ne lit.
    this.lotDemande = false;
    this.form.patchValue({ batchNumber: '' });
    this.appliquerExigenceDeDate();
  }

  demanderLeLot(): void {
    this.lotDemande = true;
  }

  estReconnu(id: string): boolean {
    return this.reconnus.has(id);
  }

  /** Cocher ou décocher un écart antérieur. */
  basculerRecidive(id: string): void {
    if (this.reconnus.has(id)) {
      this.reconnus.delete(id);
    } else {
      this.reconnus.add(id);
    }
    this.appliquerExigenceDeDate();
  }

  get recidiveDeclaree(): boolean {
    return this.reconnus.size > 0;
  }

  /**
   * La date de fabrication devient exigée dès qu'une récidive est reconnue.
   *
   * <p>C'est elle qui dira si la récidive est née AVANT ou APRÈS la clôture de
   * la CAPA censée l'avoir traitée, et de ce partage dépend le verdict
   * d'efficacité. Sans elle, une récidive déclarée ne mesure rien : elle
   * encombre. Le serveur la refuse de toute façon -- l'exiger ici évite
   * seulement d'apprendre le refus après avoir rempli tout le reste.
   */
  private appliquerExigenceDeDate(): void {
    const champ = this.form.controls.manufacturedOn;
    if (this.recidiveDeclaree) {
      champ.addValidators(Validators.required);
    } else {
      champ.removeValidators(Validators.required);
    }
    champ.updateValueAndValidity({ emitEvent: false });
  }

  /** Ouvre la relecture d'un écart antérieur, sans quitter la saisie. */
  relire(ligne: SimilarNcRow): void {
    this.dialog.open(NcRecurrenceSummaryDialogComponent, {
      data: { ncId: ligne.id, reference: ligne.reference },
      autoFocus: false,
      panelClass: 'qos-dialog-panel'
    });
  }

  /**
   * Le sélecteur de mode de défaillance n'a de sens qu'une fois le produit
   * choisi : sans produit, la question ne se pose pas.
   */
  get productChosen(): boolean {
    return !!this.form.getRawValue().productId;
  }

  /** Recharge les suggestions depuis ce qui est déjà saisi du défaut. */
  refreshSuggestions(): void {
    const { productId, title, description } = this.form.getRawValue();
    this.form.patchValue({ failureMode: '' });
    this.suggestions = [];
    const text = `${title ?? ''} ${description ?? ''}`.trim();
    if (!productId || !text) return;

    this.suggesting = true;
    this.productsService.failureModeSuggestions(productId, text).pipe(
      switchMap(found => found.length === 0
        ? of([] as FailureModeChoice[])
        : this.fmea.list(0, 50, 'ACTIVE', 'PROCESS_FMEA', productId).pipe(
            switchMap(page => page.content.length > 0
              ? this.fmea.listItems(page.content[0].id).pipe(
                  map(items => this.decorate(found, items.content)))
              : of([] as FailureModeChoice[])))),
      catchError(() => of([] as FailureModeChoice[])),
      finalize(() => (this.suggesting = false))
    ).subscribe(choices => (this.suggestions = choices));
  }

  /**
   * L'intitulé du mode de défaillance, à côté des termes qui ont motivé la
   * suggestion : une suggestion sans raison n'est pas contestable, donc pas
   * confirmable en conscience.
   */
  private decorate(found: FailureModeSuggestion[], items: FmeaItemResponse[]): FailureModeChoice[] {
    return found.map(suggestion => {
      const item = items.find(candidate => candidate.id === suggestion.fmeaItemId);
      return {
        fmeaItemId: suggestion.fmeaItemId,
        label: item?.failureMode ?? suggestion.fmeaItemId,
        matchedTerms: suggestion.matchedTerms
      };
    });
  }

  /** Terrain : récupère la position GPS et la pose dans le formulaire (affichée). */
  useMyLocation(): void {
    if (this.locating) return;
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      this.snack.open(
        $localize`:@@nc.create.geo-unsupported:La géolocalisation n'est pas disponible sur cet appareil.`,
        $localize`:@@common.ok:OK`, { duration: 4000 });
      return;
    }
    this.locating = true;
    navigator.geolocation.getCurrentPosition(
      pos => {
        this.form.patchValue({
          geoLat: Math.round(pos.coords.latitude * 1e6) / 1e6,
          geoLng: Math.round(pos.coords.longitude * 1e6) / 1e6
        });
        this.locating = false;
      },
      () => {
        this.locating = false;
        this.snack.open(
          $localize`:@@nc.create.geo-error:Impossible de récupérer la position.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
      },
      { enableHighAccuracy: true, timeout: 10000 }
    );
  }

  clearLocation(): void {
    this.form.patchValue({ geoLat: null, geoLng: null });
  }

  submit(): void {
    if (this.form.invalid || this.submitting) {
      this.form.markAllAsTouched();
      return;
    }
    // reporterId facultatif : la session courante si disponible (terrain non bloquant).
    const reporterId = this.auth.snapshot()?.userId;
    this.submitting = true;
    const {
      title, category, subcategoryCode, severity, zone, description, geoLat, geoLng,
      productId, failureMode, teamMembers, manufacturedOn, batchNumber
    } = this.form.getRawValue();
    this.nc
      .createNc({
        title: title.trim(),
        // Non nuls ici : le formulaire est valide (required).
        category: category as NcCategory,
        subcategoryCode: subcategoryCode || undefined,
        severity: severity as NcSeverity,
        zone: zone?.trim() || undefined,
        description: description.trim(),
        origin: this.origin,
        geoLat: geoLat ?? undefined,
        geoLng: geoLng ?? undefined,
        detectedAt: new Date().toISOString(),
        reporterId: reporterId || undefined,
        productId: productId || undefined,
        fmeaItemId: failureMode && failureMode !== NcCreateDialogComponent.NO_FAILURE_MODE
          ? failureMode
          : undefined,
        teamMembers,
        // La récidive déclarée part AVEC l'écart, et non par un second appel :
        // le serveur refuse l'ensemble si un écart reconnu est introuvable, et
        // créer l'écart d'abord aurait laissé la récidive se perdre en silence.
        recurrenceOfNcIds: this.recidiveDeclaree ? [...this.reconnus] : undefined,
        manufacturedOn: manufacturedOn ? NcCreateDialogComponent.jour(manufacturedOn) : undefined,
        batchNumber: batchNumber?.trim() || undefined
      })
      .pipe(
        // La NC d'abord, ses photos ensuite : l'inverse n'existe pas.
        switchMap(created => this.uploadPhotos(created).pipe(map(() => created))),
        finalize(() => (this.submitting = false))
      )
      .subscribe({
        next: created => {
          this.snack.open(this.doneMessage(created), $localize`:@@common.ok:OK`, { duration: 4000 });
          this.dialogRef.close(created);
        },
        error: err => {
          // eslint-disable-next-line no-console
          console.warn('[nc-create] failed', err?.status, err?.error?.title);
          this.snack.open(
            safeErrorMessage(err, $localize`:@@common.error-create:Erreur lors de la création.`),
            $localize`:@@common.ok:OK`,
            { duration: 4000 }
          );
        }
      });
  }

  /**
   * Le jour tel qu'il a été choisi, en `AAAA-MM-JJ`.
   *
   * <p>Et non `toISOString()`, qui ramène à UTC : un 17 mars choisi à Casablanca
   * en heure d'été y part en 16 mars, et le partage « avant ou après la clôture »
   * se jouerait sur un jour qui n'a pas été saisi.
   */
  private static jour(date: Date): string {
    const mois = String(date.getMonth() + 1).padStart(2, '0');
    const jour = String(date.getDate()).padStart(2, '0');
    return `${date.getFullYear()}-${mois}-${jour}`;
  }

  cancel(): void {
    this.dialogRef.close();
  }

  /**
   * Ajoute les photos prises ou choisies, en refusant tout de suite ce que le
   * serveur refuserait : une photo rejetée après la création serait perdue.
   */
  onPhotosSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const picked = Array.from(input.files ?? []);
    // Réinitialise pour autoriser la re-sélection de la même photo.
    input.value = '';

    for (const file of picked) {
      if (this.photos.length >= this.maxPhotos) {
        this.snack.open(
          $localize`:@@nc.create.photo-limit:Dix photos au maximum par déclaration.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
        return;
      }
      if (!this.acceptedPhotoTypes.split(',').includes(file.type)) {
        this.snack.open(
          $localize`:@@nc.create.photo-type:Format non accepté — JPEG, PNG, WebP ou HEIC.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
        continue;
      }
      if (file.size > this.maxPhotoBytes) {
        this.snack.open(
          $localize`:@@nc.create.photo-too-large:Photo trop lourde — 10 Mo au maximum.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
        continue;
      }
      this.photos = [...this.photos, file];
    }
  }

  removePhoto(file: File): void {
    this.photos = this.photos.filter(f => f !== file);
  }

  removePhotoAria(name: string): string {
    return $localize`:@@nc.create.photo-remove-aria:Retirer ${name}:name:`;
  }

  /** Taille lisible, en Ko ou Mo selon l'ordre de grandeur. */
  formatSize(bytes: number): string {
    return bytes >= 1024 * 1024
      ? `${(bytes / (1024 * 1024)).toFixed(1)} Mo`
      : `${Math.max(1, Math.round(bytes / 1024))} Ko`;
  }

  /**
   * Dépose les photos une à une sur la NC créée.
   *
   * <p>Une NC mise en file hors-ligne n'a pas encore d'identifiant serveur et
   * un fichier ne se met pas en file : ses photos ne partent pas, et le message
   * de fin le dit. Un échec d'envoi ne détruit pas la NC, déjà déclarée.
   */
  private uploadPhotos(created: NcResponse): Observable<unknown> {
    if (this.photos.length === 0 || created.pendingSync) {
      return of(null);
    }
    this.uploaded = 0;
    return from(this.photos).pipe(
      concatMap(file =>
        this.nc.uploadPhoto(created.id, file).pipe(
          tap(() => this.uploaded++),
          catchError(err => {
            // eslint-disable-next-line no-console
            console.warn('[nc-create] uploadPhoto failed', err?.status, err?.error?.type);
            return of(null);
          })
        )
      ),
      toArray()
    );
  }

  /** Le message dit ce qui est réellement joint, pas ce qui était prévu. */
  private doneMessage(created: NcResponse): string {
    const total = this.photos.length;
    if (created.pendingSync) {
      return total === 0
        ? $localize`:@@nc.create.success-offline:NC enregistrée hors-ligne — elle sera synchronisée au retour du réseau.`
        : $localize`:@@nc.create.success-offline-photos:NC enregistrée hors-ligne — les photos n'ont pas pu être jointes : ajoutez-les depuis la fiche au retour du réseau.`;
    }
    if (total === 0) {
      return $localize`:@@nc.create.success:Non-conformité déclarée.`;
    }
    if (this.uploaded === total) {
      return $localize`:@@nc.create.success-with-photos:Non-conformité déclarée, photos jointes.`;
    }
    return $localize`:@@nc.create.success-partial-photos:Non-conformité déclarée, mais des photos n'ont pas pu être envoyées — ajoutez-les depuis la fiche.`;
  }
}
