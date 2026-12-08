import { Component, ElementRef, Inject, OnDestroy, OnInit, Optional } from '@angular/core';
import { catalogOptions } from '../../../../core/catalogs/catalog-overrides';
import { AbstractControl, FormBuilder, ValidationErrors, Validators } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Observable, Subject, from, of } from 'rxjs';
import { catchError, concatMap, finalize, map, switchMap, takeUntil, tap, toArray } from 'rxjs/operators';

import { AuthService } from '../../../../core/auth/auth.service';
import { findExactPerson, personName } from '../../../../core/directory/directory-names';
import { DirectoryService } from '../../../../core/directory/directory.service';
import { DirectoryUser } from '../../../../core/directory/directory.types';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { CAPA_CRITICITIES, CAPA_SOURCES, CapaSourceRegister, capaSourceLabel, capaSourceRegister } from '../../capa.labels';
import { CapaSourceRefOption, CapaSourceRefService, SOURCE_REF_PAGE_SIZE } from '../../source-registry/capa-source-ref.service';
import { CapaService } from '../../capa.service';
import { CapaActionType, CapaCriticity, CapaSourceType, CapaType, OpenCapaRequest } from '../../capa.types';

/**
 * Nature de l'action que porte la CAPA : endiguement, corrective ou préventive.
 *
 * <p>L'endiguement qualifie l'ACTION, pas le dossier : un dossier de pur
 * endiguement ne se clôturerait jamais (ISO 9001 §10.2), il naîtrait bloqué.
 * Choisi ici, il ouvre donc un dossier correctif dont l'action est typée
 * endiguement — la distinction même que porte l'étape D3 de la 8D.
 */
export type CapaNature = CapaActionType;

/** Ce qu'un autre écran peut proposer à la création — l'utilisateur garde la main sur tout. */
export interface CapaCreatePrefill {
  title?: string;
  description?: string;
  sourceRef?: string;
  type?: CapaNature;
  criticity?: CapaCriticity;
  dueDate?: string;
  /**
   * Un nom écrit en clair ailleurs — le propriétaire d'un risque —, proposé
   * comme responsable s'il désigne EXACTEMENT une personne de l'annuaire (nom
   * ou adresse, accents et casse ignorés).
   */
  ownerHint?: string;
  /**
   * Le compte de cette personne quand l'autre écran le connaît (propriétaire
   * d'un risque choisi dans l'annuaire, ADR 0092) : proposé tel quel, sans
   * rapprochement par le nom ; `ownerHint` sert alors de nom affiché.
   */
  ownerAccountId?: string;
}

/** La source d'où l'on ouvre la CAPA : fixée, affichée, jamais modifiable ici. */
export interface CapaCreateSource {
  type: CapaSourceType;
  /** Ce que l'utilisateur reconnaît : « NC-2026-0001 », « AUD-2026-0003 / constat 2 », « R-001 ». */
  reference: string;
  /**
   * L'identifiant du projet DMAIC, quand la source EST un projet.
   *
   * `reference` en porte le titre, qui s'affiche et qui se modifie. Sans cet
   * identifiant, le renvoi du dossier vers son projet disparaitrait au premier
   * renommage, sans erreur et sans trace.
   */
  dmaicProjectId?: string;
}

/** Ce que rend la fenêtre : l'identifiant du dossier, plus ce que l'écran d'origine y a joint. */
export interface CapaOpened {
  capaId: string;
  /**
   * L'action telle qu'elle vient d'être saisie, pour l'écran qui reprend la
   * ligne — nature et criticité comprises : la fiche DMAIC les recopie pour que
   * son rapport client les lise sans interroger le module CAPA.
   */
  action?: {
    title: string;
    ownerId?: string;
    ownerName?: string;
    dueDate?: string;
    nature?: CapaActionType;
    criticity?: CapaCriticity;
  };
}

export interface CapaCreateDialogData {
  /**
   * `open` (défaut) : ouvrir un dossier et son action. `define-action` : définir
   * l'action d'un dossier qui n'en a pas — ancien, ou ouvert par un automate.
   * Le même formulaire, réduit : un quatrième formulaire divergerait.
   */
  mode?: 'open' | 'define-action';
  /** Le dossier dont on définit l'action (mode `define-action`). */
  caseId?: string;
  /** Absente : création libre depuis la liste, la source se choisit. */
  source?: CapaCreateSource;
  prefill?: CapaCreatePrefill;
  /** La criticité découle de l'écran d'origine (cotation d'un risque) : affichée, non modifiable. */
  lockCriticity?: boolean;
  /**
   * La vérification d'efficacité est IMPOSÉE par la source, et son critère est
   * rédigé par la règle : la question « exigée ? » n'est pas posée, le critère
   * n'est pas saisissable, et les deux sont montrés tels qu'ils seront écrits.
   *
   * <p>Un seul cas aujourd'hui : l'écart sur objectif qualité (ADR 0133 §4,
   * ADR 0143). Le serveur les impose de son côté — ce qui est affiché ici ne
   * part pas, et ne peut donc pas diverger de ce qui sera enregistré.
   */
  imposedVerification?: { criterion: string };
  /**
   * La nature de `prefill.type` est IMPOSÉE : seule elle est proposée, cochée.
   *
   * <p>Pour les disciplines du traitement 8D, qui ne parlent chacune que d'une
   * nature (D3 endigue, D5 corrige, D7 prévient). Sans cela, le bouton d'une
   * discipline ouvrait les trois choix avec « Corrective » pré-cochée, et la
   * première action de confinement d'un écart naissait corrective.
   */
  lockType?: boolean;
  /**
   * Comment l'écran d'origine ouvre le dossier — sa propre route serveur, qui
   * fixe la source et garde le lien (NC, constat, risque). Absent : la route
   * de création libre du module CAPA.
   */
  open?: (request: OpenCapaRequest) => Observable<CapaOpened>;
}

/**
 * LA fenêtre de création d'une CAPA, d'où qu'on l'ouvre (ADR 0088).
 *
 * Elle ouvre le dossier avec sa PREMIÈRE action : intitulé, nature, responsable
 * et échéance sont à la fois ceux du dossier et de cette action, saisis une
 * fois. Le dossier en portera d'autres ensuite, ajoutées depuis son tableau
 * (ADR 0115) ; cette fenêtre-ci ne sert qu'à l'ouvrir. Le responsable se
 * choisit dans l'annuaire du client en lecture restreinte (ADR 0091), ouvert à
 * tout membre, et devient le pilote du dossier. Par défaut : soi-même.
 */
@Component({
  selector: 'qos-capa-create-dialog',
  templateUrl: './capa-create-dialog.component.html',
  styleUrls: ['./capa-create-dialog.component.scss'],
  standalone: false
})
export class CapaCreateDialogComponent implements OnInit, OnDestroy {

  submitting = false;

  /**
   * Pièces choisies AVANT que le dossier existe. Elles ne partent qu'après la
   * création : le serveur classe une preuve sous un dossier, il n'y a rien à
   * quoi la rattacher tant que le dossier n'a pas d'identifiant.
   */
  attachments: File[] = [];

  /** Nombre de pièces déjà envoyées, pour dire où en est le dépôt. */
  uploaded = 0;

  /** Mêmes limites que la carte « Preuves » de la fiche : 10 Mo, 10 pièces. */
  readonly maxEvidenceBytes = 10 * 1024 * 1024;
  readonly maxEvidences = 10;
  readonly acceptedTypes =
    'application/pdf,image/jpeg,image/png,image/webp,image/heic,.docx,.xlsx';

  /**
   * L'endiguement d'abord : c'est l'action qu'on prend le jour même, avant même
   * de connaître la cause. Le mettre en tête, c'est suivre l'ordre réel du
   * terrain plutôt que l'ordre alphabétique d'une énumération.
   */
  /** Les valeurs de la plateforme : le repli quand le client n'a rien réglé. */
  private readonly naturesPlateforme: { value: CapaNature; label: string }[] = [
    { value: 'CONTAINMENT', label: $localize`:@@capa.action-type.containment:Confinement` },
    { value: 'CORRECTIVE', label: $localize`:@@capa.type.corrective:Corrective` },
    { value: 'PREVENTIVE', label: $localize`:@@capa.type.preventive:Préventive` }
  ];

    /** Dans l'ordre et les mots du client (ADR 0111). */
  readonly natures = catalogOptions<CapaNature>('capa-nature', this.naturesPlateforme);
  readonly criticities = CAPA_CRITICITIES;
  readonly sourceTypes = CAPA_SOURCES.filter(s => s.manual);

  /** Pas d'échéance dans le passé : le dossier naîtrait en retard (le serveur le refuse aussi). */
  readonly today = localIsoDate(new Date());

  /** Vrai le temps de chercher dans l'annuaire le propriétaire indiqué par l'écran d'origine. */
  matchingOwner = false;
  /** Le propriétaire indiqué n'a pas pu être rapproché d'un compte : on le dit. */
  private ownerHintUnmatched = false;

  /**
   * Le nom recopié avec chaque compte rencontré : le sien pour l'utilisateur
   * connecté, celui de l'annuaire pour les personnes choisies. Jamais l'adresse
   * quand un nom existe.
   */
  private readonly names = new Map<string, string>();

  /**
   * Les références proposées pour la source choisie, quand elle en désigne une.
   * `null` tant que rien n'est chargé — distinct de la liste vide, qui dit que
   * le registre est bien là mais n'a rien à proposer.
   */
  sourceRefOptions: CapaSourceRefOption[] | null = null;

  /** Vrai le temps d'interroger le registre. */
  loadingSourceRefs = false;

  /**
   * Le registre n'a pas répondu. On le DIT, et on propose de réessayer : une
   * liste vide laisserait croire qu'il n'y a rien à choisir, et pousserait à
   * ouvrir un dossier sans rattachement — exactement ce que ce champ empêche.
   */
  sourceRefsFailed = false;

  /** Coupe les chargements en cours quand la fenêtre se ferme. */
  private readonly destroyed = new Subject<void>();

  readonly form = this.fb.nonNullable.group({
    title: ['', [Validators.required, notBlank, Validators.maxLength(255)]],
    description: ['', [Validators.maxLength(4000)]],
    type: ['CORRECTIVE' as CapaNature, [Validators.required]],
    criticity: ['MEDIUM' as CapaCriticity, [Validators.required]],
    // Le responsable : l'identifiant du COMPTE DE CONNEXION (`sub`), rendu par
    // le sélecteur de l'annuaire ; son nom est recopié à l'envoi.
    assigneeId: ['', [Validators.required]],
    dueDate: ['', [Validators.required, notInPast]],
    // « AUTRE » par défaut, et non plus « détection interne » : cette dernière
    // n'est plus proposée, faute d'adosser le dossier à un registre, et le
    // défaut devait donc changer — un `mat-select` dont la valeur n'est dans
    // aucune de ses options s'affiche vide, et le champ paraît non renseigné
    // alors qu'il porte une valeur.
    //
    // « Autre » et non « l'écart » : un défaut adossé à un registre rendrait la
    // référence OBLIGATOIRE à chaque ouverture, y compris pour un dossier qui ne
    // traite ni écart, ni constat, ni risque. C'est exactement ce que
    // « détection interne » permettait, et c'est légitime ; ce qui ne l'était
    // pas, c'est de l'offrir à qui venait citer un écart.
    sourceType: ['OTHER' as CapaSourceType, [Validators.required]],
    // Obligatoire dès que la source désigne un objet de la plateforme : le
    // validateur est posé par `applySourceRegister`, pas ici, car il suit la
    // source choisie.
    sourceRef: ['', [Validators.maxLength(255)]],
    // La vérification d'efficacité (ADR 0073), décidée à l'ouverture : `null`
    // tant que la question n'est pas tranchée — aucune réponse pré-cochée.
    verificationRequired: [null as boolean | null],
    verificationAssigneeId: [null as string | null],
    verificationInstructions: ['', [Validators.maxLength(4000)]],
    // Le critère d'efficacité : facultatif à l'ouverture, mais c'est ici
    // qu'il a le plus de valeur — posé avant la mesure, il ne peut pas
    // être ajusté en voyant le résultat (ADR 0108).
    effectivenessCriterion: ['', [Validators.maxLength(2000)]]
  });

  /** Le nom d'annuaire du vérificateur choisi, recopié dans le dossier avec son compte. */
  private verifierName: string | undefined;

  readonly data: CapaCreateDialogData;

  constructor(
    private readonly fb: FormBuilder,
    private readonly capa: CapaService,
    private readonly directory: DirectoryService,
    private readonly sourceRefs: CapaSourceRefService,
    private readonly auth: AuthService,
    private readonly snack: MatSnackBar,
    private readonly dialogRef: MatDialogRef<CapaCreateDialogComponent, CapaOpened>,
    private readonly hote: ElementRef<HTMLElement>,
    @Optional() @Inject(MAT_DIALOG_DATA) data: CapaCreateDialogData | null
  ) {
    this.data = data ?? {};
    const p = this.data.prefill ?? {};
    this.form.patchValue({
      title: p.title ?? '',
      description: p.description ?? '',
      type: p.type ?? 'CORRECTIVE',
      criticity: p.criticity ?? 'MEDIUM',
      dueDate: p.dueDate && p.dueDate >= this.today ? p.dueDate : '',
      sourceRef: p.sourceRef ?? ''
    });
    // Posés à la construction, hors de tout rendu : le mode ne change pas
    // pendant la vie de la fenêtre.
    if (this.data.source) {
      this.form.patchValue({ sourceType: this.data.source.type, sourceRef: this.data.source.reference });
    }
    if (this.data.lockCriticity || this.isDefineAction) {
      this.form.controls.criticity.disable();
    }
    // À l'ouverture, d'où qu'on vienne, la question de la vérification se
    // TRANCHE : c'est la même décision de clôture pour toutes les sources, et
    // personne ne repasserait par « Modifier » pour la poser. Le validateur est
    // posé ICI, à la construction — jamais pendant un rendu, où il ferait
    // basculer `form.invalid` au milieu de la passe (NG0100). Le mode « définir
    // l'action » ne la pose pas : le dossier existe, sa décision se règle dans
    // « Modifier » — deux endroits pour la même décision, le dernier gagnerait
    // en silence.
    //
    // PAS POUR UN ENDIGUEMENT : la question ne lui est pas posée (voir
    // `demandeEfficacite`), et un validateur posé sur une question qu'on
    // n'affiche pas rendrait le formulaire invalide sans rien montrer — le
    // bouton refuserait d'enregistrer en silence.
    this.appliquerExigenceDeVerification();
  }

  /**
   * Pose ou retire l'obligation de trancher la vérification, selon la nature.
   *
   * <p>Appelée à la construction, puis à chaque changement de nature. Hors de
   * tout rendu dans les deux cas : la seconde vient d'un clic, et basculer
   * `form.invalid` au milieu d'une passe de détection est précisément ce qui a
   * produit quatre NG0100 sur ce bloc.
   */
  private appliquerExigenceDeVerification(): void {
    const exigence = this.form.controls.verificationRequired;
    if (this.demandeEfficacite) {
      exigence.addValidators(Validators.required);
    } else {
      exigence.removeValidators(Validators.required);
      // La réponse déjà donnée est effacée : passée à l'endiguement, la
      // question n'est plus affichée, et laisser un « oui » partirait vers le
      // serveur sans que personne ne l'ait vu à l'écran.
      exigence.setValue(null, { emitEvent: false });
    }
    exigence.updateValueAndValidity({ emitEvent: false });
  }

  ngOnInit(): void {
    // La référence de la source : chargée pour la source initiale, puis
    // rechargée à chaque changement. Branché ICI et non dans le constructeur :
    // le premier chargement doit pouvoir rendre sa réponse après le premier
    // rendu sans faire varier `form.invalid` au milieu d'une passe (NG0100).
    this.applySourceRegister(this.sourceRegister, false);
    this.form.controls.sourceType.valueChanges
      .pipe(takeUntil(this.destroyed))
      .subscribe(type => this.applySourceRegister(capaSourceRegister(type), true));
    // La nature décide si l'efficacité se demande : passer à l'endiguement
    // retire la question et son obligation, en revenir les repose.
    this.form.controls.type.valueChanges
      .pipe(takeUntil(this.destroyed))
      .subscribe(() => this.appliquerExigenceDeVerification());
    // Soi-même par défaut : c'est ce qui se faisait avant, et c'est modifiable.
    const me = this.auth.snapshot();
    if (me?.userId) {
      if (me.displayName) {
        this.names.set(me.userId, me.displayName);
      }
      this.form.controls.assigneeId.setValue(me.userId);
    }
    // Le propriétaire désigné ailleurs, s'il désigne exactement une personne de
    // l'annuaire, prend la place de « soi-même ».
    const hint = this.data.prefill?.ownerHint?.trim();
    const account = this.data.prefill?.ownerAccountId;
    if (account) {
      if (hint) {
        this.names.set(account, hint);
      }
      this.form.controls.assigneeId.setValue(account);
    } else if (hint) {
      this.matchingOwner = true;
      findExactPerson(this.directory, hint).subscribe(person => {
        this.matchingOwner = false;
        if (person) {
          this.names.set(person.accountId, personName(person));
          this.form.controls.assigneeId.setValue(person.accountId);
        } else {
          this.ownerHintUnmatched = true;
        }
      });
    }
  }

  ngOnDestroy(): void {
    this.destroyed.next();
    this.destroyed.complete();
  }

  // ---------- la référence de la source ----------

  /**
   * Le registre d'où se tire la référence de la source choisie, ou `undefined`
   * quand la source ne désigne aucun objet (détection interne, alerte IoT,
   * « autre ») : là, le texte libre reste la seule réponse honnête.
   */
  get sourceRegister(): CapaSourceRegister | undefined {
    return capaSourceRegister(this.form.controls.sourceType.value);
  }

  /**
   * La source désigne-t-elle un écart ?
   *
   * <p>Les deux registres d'écarts — interne, et externe pour une réclamation
   * client — mènent au même endroit : le serveur lit l'origine SUR L'ÉCART
   * cité, et l'indice du champ le dit.
   */
  get citeUnEcart(): boolean {
    const registre = this.sourceRegister;
    return registre === 'nc-internal' || registre === 'nc-external';
  }

  /** Combien de fiches la liste propose au plus — repris dans l'indication. */
  readonly pageSize = SOURCE_REF_PAGE_SIZE;

  /**
   * La liste est pleine : il y a vraisemblablement des fiches plus anciennes
   * qu'elle ne montre pas. Le dire évite de conclure qu'une référence absente
   * n'existe pas.
   */
  get sourceRefTruncated(): boolean {
    return (this.sourceRefOptions?.length ?? 0) >= SOURCE_REF_PAGE_SIZE;
  }

  /**
   * Compare deux références. Déclaré pour que `mat-select` retrouve la valeur
   * héritée de l'écran d'origine malgré les espaces de recopie.
   */
  readonly sameRef = (a: string | null, b: string | null): boolean =>
    (a ?? '').trim() === (b ?? '').trim();

  /** Vrai quand la référence se CHOISIT au registre au lieu de se taper. */
  get sourceRefIsPicked(): boolean {
    return !!this.sourceRegister && !this.sourceRefsFailed;
  }

  /**
   * Charge les références du registre et pose — ou retire — l'obligation.
   *
   * <p>La valeur déjà saisie est effacée au changement de source : « NC-2026-018 »
   * conservé sous la source « Risque » désignerait un objet qui n'existe pas
   * dans le registre interrogé, et le dossier mentirait sur sa cause. Elle est
   * en revanche CONSERVÉE quand l'écran d'origine l'a fournie, ou quand on
   * revient sur la même source.
   */
  private applySourceRegister(register: CapaSourceRegister | undefined, clearValue: boolean): void {
    const control = this.form.controls.sourceRef;
    if (clearValue) {
      control.setValue('');
    }
    this.sourceRefOptions = null;
    this.sourceRefsFailed = false;
    this.loadingSourceRefs = false;

    control.setValidators(register
      ? [Validators.required, notBlank, Validators.maxLength(255)]
      : [Validators.maxLength(255)]);
    control.updateValueAndValidity({ emitEvent: false });

    if (!register) {
      return;
    }
    this.loadingSourceRefs = true;
    this.sourceRefs.options(register).pipe(takeUntil(this.destroyed)).subscribe({
      next: options => {
        this.loadingSourceRefs = false;
        this.sourceRefOptions = options;
        // Une référence héritée de l'écran d'origine qui ne figure pas dans la
        // page chargée est AJOUTÉE à la liste plutôt que perdue : la page ne
        // porte que les plus récentes, et l'objet désigné peut être plus ancien.
        const herite = control.value?.trim();
        if (herite && !options.some(o => o.reference === herite)) {
          this.sourceRefOptions = [{ reference: herite, label: herite }, ...options];
        }
      },
      error: () => {
        this.loadingSourceRefs = false;
        this.sourceRefsFailed = true;
        // Le registre est muet : on retombe sur la saisie libre, toujours
        // obligatoire. Bloquer l'ouverture du dossier parce qu'une liste n'a pas
        // répondu punirait l'utilisateur d'une panne qui n'est pas la sienne.
        control.setValidators([Validators.required, notBlank, Validators.maxLength(255)]);
        control.updateValueAndValidity({ emitEvent: false });
      }
    });
  }

  /** Nouvel essai après un registre muet. */
  retrySourceRefs(): void {
    this.applySourceRegister(this.sourceRegister, false);
  }

  /** Le sélecteur rend la personne choisie : son nom part avec son compte. */
  onOwner(user: DirectoryUser | null): void {
    if (user) {
      this.names.set(user.accountId, personName(user));
    }
  }

  /** Le vérificateur choisi : son nom d'annuaire part avec son compte, comme pour l'édition. */
  onVerifier(user: DirectoryUser | null): void {
    this.verifierName = user ? personName(user) : undefined;
  }

  get isDefineAction(): boolean {
    return this.data.mode === 'define-action';
  }

  /** L'endiguement est choisi : on explique que le dossier reste correctif. */
  get isContainment(): boolean {
    return this.form.controls.type.value === 'CONTAINMENT';
  }

  /**
   * Les natures proposées : toutes, ou LA SEULE que l'écran appelant impose.
   *
   * <p>Une discipline du traitement 8D ne parle que d'une nature — le D3
   * endigue, le D5 corrige, le D7 prévient. Son bouton ouvrait pourtant cette
   * fenêtre avec les trois choix et « Corrective » pré-cochée : la première
   * action de confinement d'un écart, écrite depuis le D3, naissait donc
   * corrective, et le registre CAPA l'affichait sous ce faux type. La nature
   * n'est pas une question quand la réponse est écrite au-dessus du bouton.
   */
  get naturesProposees(): ReadonlyArray<{ value: CapaNature; label: string }> {
    const imposee = this.data.lockType ? this.data.prefill?.type : undefined;
    if (!imposee) {
      return this.natures;
    }
    return this.natures.filter(n => n.value === imposee);
  }

  /** Vrai quand la nature est imposée : le choix est montré, non proposé. */
  get natureImposee(): boolean {
    return !!this.data.lockType && !!this.data.prefill?.type;
  }

  /**
   * Vrai quand l'ouverture doit poser la question de l'EFFICACITÉ — critère
   * (ADR 0108) et exigence de vérification (ADR 0073).
   *
   * <p>Jamais pour un endiguement : une mesure qui contient l'effet ne prétend
   * pas supprimer la cause, il n'y a donc rien à mesurer sur elle (ISO 9001
   * §10.2). Lui demander un critère d'efficacité revenait à faire promettre un
   * résultat à un geste qui n'en poursuit pas, et la question se reposera au
   * premier correctif — celui-là, justement, qui le promet.
   */
  get demandeEfficacite(): boolean {
    return !this.isDefineAction && !this.isContainment && !this.verificationImposee;
  }

  /**
   * La source impose la vérification et son critère : rien à trancher, rien à
   * saisir — et donc rien à valider non plus.
   */
  get verificationImposee(): boolean {
    return !!this.data.imposedVerification;
  }

  /** Le critère que le serveur écrira, montré avant d'enregistrer. */
  get critereImpose(): string {
    return this.data.imposedVerification?.criterion ?? '';
  }

  get dialogTitle(): string {
    return this.isDefineAction
      ? $localize`:@@capa.open.define-title:Définir l'action`
      : $localize`:@@capa.open.title:Nouvelle CAPA`;
  }

  get submitLabel(): string {
    return this.isDefineAction
      ? $localize`:@@capa.open.define-submit:Enregistrer l'action`
      : $localize`:@@capa.open.submit:Créer la CAPA`;
  }

  /** La source est fixée par l'écran d'origine : ni la choisir ni la référencer ici. */
  get sourceLocked(): boolean {
    return !!this.data.source;
  }

  get sourceLabel(): string {
    return this.data.source ? capaSourceLabel(this.data.source.type) : '';
  }

  /**
   * Le nom du propriétaire désigné ailleurs, quand il n'a pas pu être rapproché
   * d'un compte : l'utilisateur sait ainsi qui chercher, au lieu de croire que
   * la fenêtre a ignoré l'information.
   */
  get unmatchedOwnerHint(): string | null {
    const hint = this.data.prefill?.ownerHint?.trim();
    return hint && this.ownerHintUnmatched ? hint : null;
  }

  /**
   * Les champs dont l'absence bloque l'enregistrement, nommés comme l'écran les
   * nomme.
   *
   * <p>Cette table existe pour que le refus se LISE. Le nom d'un contrôle
   * (`assigneeId`) n'est pas un mot de l'utilisateur ; sans traduction, le
   * message dirait « assigneeId » à un pilote qualité.
   */
  private static libelleDu(controle: string): string {
    switch (controle) {
      case 'title': return $localize`:@@capa.open.field-title:Intitulé`;
      case 'type': return $localize`:@@capa.open.field-type:Nature`;
      case 'criticity': return $localize`:@@capa.open.field-criticity:Criticité`;
      case 'assigneeId': return $localize`:@@capa.open.field-owner:Responsable`;
      case 'dueDate': return $localize`:@@capa.open.field-due:Échéance`;
      case 'sourceType': return $localize`:@@capa.open.field-source:Source`;
      case 'sourceRef': return $localize`:@@capa.open.field-source-ref:Référence de la source`;
      case 'verificationRequired':
        return $localize`:@@capa.open.field-verification:Vérification d'efficacité requise`;
      case 'verificationAssigneeId':
        return $localize`:@@capa.open.field-verifier:Vérificateur`;
      default: return controle;
    }
  }

  /**
   * Le premier élément fautif dans l'ordre de l'écran, pour y emmener.
   *
   * <p>On interroge le DOM et non le formulaire : l'ordre des contrôles dans le
   * groupe n'est pas celui des champs à l'écran, et c'est l'ordre vu qui compte
   * pour qui cherche ce qui manque. Donner le focus fait aussi défiler la
   * fenêtre jusqu'à lui — le champ fautif est souvent sous la ligne de pliure.
   */
  private premierChampFautif(): HTMLElement | null {
    const fautif = this.hote.nativeElement.querySelector<HTMLElement>(
      '.ng-invalid[formControlName], mat-radio-group.ng-invalid');
    if (!fautif) {
      return null;
    }
    // Un groupe de boutons radio n'est pas focalisable lui-même : c'est son
    // premier bouton qui reçoit le focus.
    return fautif.matches('mat-radio-group')
      ? fautif.querySelector<HTMLElement>('input[type="radio"], button') ?? fautif
      : fautif;
  }

  submit(): void {
    if (this.submitting) {
      return;
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      // DIRE CE QUI MANQUE, et ne jamais se contenter de ne rien faire.
      //
      // Releve en recette : depuis un ecart, « Creer la CAPA » ne produisait
      // RIEN -- pas de dossier, pas d'erreur, pas un mot. La question de la
      // verification d'efficacite est obligatoire a l'ouverture et n'a aucune
      // reponse pre-cochee ; laissee vide, elle invalidait le formulaire, et ce
      // retour muet etait le seul retour. Le pilote cliquait, recliquait, et
      // concluait que l'enregistrement ne marchait pas.
      //
      // `markAllAsTouched` ne suffit pas : il revele les erreurs des champs qui
      // en AFFICHENT une, or un groupe de boutons radio n'en affiche pas, et un
      // champ situe hors de la zone visible de la fenetre n'est de toute facon
      // pas regarde. On nomme donc les champs, et l'on emmene au premier.
      const manquants = Object.entries(this.form.controls)
        .filter(([, c]) => c.invalid)
        .map(([nom]) => CapaCreateDialogComponent.libelleDu(nom));
      this.snack.open(
        manquants.length
          ? $localize`:@@capa.open.missing:À compléter avant d'enregistrer : ${manquants.join(', ')}:champs:`
          : $localize`:@@capa.open.invalid:La demande est incomplète : vérifiez les champs signalés.`,
        $localize`:@@common.close:Fermer`,
        { duration: 8000 });
      this.premierChampFautif()?.focus();
      return;
    }
    const v = this.form.getRawValue();
    this.submitting = true;
    // L'endiguement qualifie l'ACTION ; le DOSSIER, lui, reste correctif pour
    // rester clôturable (ISO 9001 §10.2).
    const containment = v.type === 'CONTAINMENT';
    const request: OpenCapaRequest = {
      title: v.title.trim(),
      description: v.description.trim() || undefined,
      type: containment ? 'CORRECTIVE' : (v.type as Exclude<CapaType, 'CONTAINMENT'>),
      actionType: v.type,
      criticity: v.criticity,
      ownerId: v.assigneeId,
      ownerName: this.names.get(v.assigneeId),
      dueDate: v.dueDate
    };
    // L'efficacité ne part que si elle a été demandée : un endiguement n'a ni
    // critère ni décision de vérification, et les champs du formulaire gardent
    // leur valeur par défaut.
    if (this.demandeEfficacite) {
      Object.assign(request, this.verificationDecision(v));
      // La clé n'apparaît que si le critère est saisi. Poser
      // `effectivenessCriterion: undefined` enverrait un champ vide au serveur
      // et l'écran d'évaluation prendrait une chaîne vide pour un critère posé.
      const critere = v.effectivenessCriterion.trim();
      if (critere) {
        request.effectivenessCriterion = critere;
      }
    }
    // LA SOURCE PART TOUJOURS, imposee ou choisie.
    //
    // Elle ne partait pas quand l'ecran d'origine l'imposait, au motif que cet
    // ecran passe par une route qui la pose lui-meme. C'est vrai de
    // l'escalade d'un ecart, d'un constat d'audit et d'un risque -- pas du
    // bouton d'une discipline du 8D, qui ouvre le dossier par la route libre.
    // Le dossier naissait donc « interne » sans reference : present au
    // registre, introuvable au D3, au D5, au D7 et dans le rapport 8D, parce
    // que la fiche de l'ecart retrouve ses dossiers PAR LEUR SOURCE.
    //
    // Envoyer la source imposee est inoffensif pour les routes qui la posent :
    // elles la fixent cote serveur et ignorent celle du corps.
    request.sourceType = this.data.source?.type ?? v.sourceType;
    const reference = (this.data.source?.reference ?? v.sourceRef).trim();
    request.sourceRef = reference || undefined;

    this.persist(request)
      .pipe(
        // Le dossier d'abord, ses pièces ensuite : l'inverse n'existe pas.
        switchMap(opened => this.uploadAttachments(opened)),
        finalize(() => (this.submitting = false))
      )
      .subscribe({
        next: opened => {
          this.snack.open(this.doneMessage(), $localize`:@@common.ok:OK`, { duration: 2500 });
          this.dialogRef.close({
            ...opened,
            action: {
              title: request.title, ownerId: request.ownerId, ownerName: request.ownerName,
              dueDate: request.dueDate, nature: v.type, criticity: v.criticity
            }
          });
        },
        error: err => {
          // eslint-disable-next-line no-console
          console.warn('[capa-create] failed', err?.status, err?.error?.title);
          this.snack.open(
            safeErrorMessage(err, $localize`:@@common.error-create:Erreur lors de la création.`),
            $localize`:@@common.ok:OK`,
            { duration: 4000 }
          );
        }
      });
  }

  /**
   * La décision de vérification telle qu'elle part avec l'ouverture : le
   * vérificateur, son nom et les consignes seulement si elle est exigée — le
   * serveur refuse de désigner quelqu'un pour une vérification non exigée.
   */
  private verificationDecision(v: {
    verificationRequired: boolean | null;
    verificationAssigneeId: string | null;
    verificationInstructions: string;
  }): Partial<OpenCapaRequest> {
    if (v.verificationRequired === null) {
      return {};
    }
    if (!v.verificationRequired) {
      return { verificationRequired: false };
    }
    return {
      verificationRequired: true,
      verificationAssigneeId: v.verificationAssigneeId ?? undefined,
      verificationAssigneeName: v.verificationAssigneeId ? this.verifierName : undefined,
      verificationInstructions: v.verificationInstructions.trim() || undefined
    };
  }

  /** Une écriture : le dossier et son action, ou l'action d'un dossier existant. */
  private persist(request: OpenCapaRequest): Observable<CapaOpened> {
    if (this.isDefineAction && this.data.caseId) {
      const caseId = this.data.caseId;
      return this.capa.addAction(caseId, {
        title: request.title,
        description: request.description,
        // La nature CHOISIE, endiguement compris : c'est l'action qu'on définit.
        actionType: request.actionType ?? request.type,
        assigneeId: request.ownerId,
        assigneeName: request.ownerName,
        dueDate: request.dueDate
      }).pipe(map(() => ({ capaId: caseId })));
    }
    if (this.data.open) {
      return this.data.open(request);
    }
    // La cle du projet ne passe pas par le formulaire : elle vient de l'ecran
    // d'origine, qui seul la connait, et rien ne la rend modifiable. AJOUTEE
    // SEULEMENT SI ELLE EXISTE : la poser a `undefined` faisait porter la cle
    // a toute ouverture, y compris celles qui n'ont pas de projet.
    const cle = this.data.source?.dmaicProjectId;
    return this.capa.openCase(cle ? { ...request, sourceDmaicProjectId: cle } : request)
      .pipe(map(c => ({ capaId: c.id })));
  }

  /**
   * Ajoute les fichiers choisis à la file, en refusant tout de suite ce que le
   * serveur refuserait de toute façon — un fichier trop lourd rejeté après la
   * création laisserait un dossier créé et une pièce perdue.
   */
  onFilesSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const picked = Array.from(input.files ?? []);
    // Réinitialise pour autoriser la re-sélection du même fichier.
    input.value = '';

    for (const file of picked) {
      if (this.attachments.length >= this.maxEvidences) {
        this.snack.open(
          $localize`:@@capa.create.evidence-limit:Dix pièces au maximum par dossier.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
        return;
      }
      if (file.size > this.maxEvidenceBytes) {
        this.snack.open(
          $localize`:@@capa.evidence.too-large:Pièce trop lourde — 10 Mo au maximum.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
        continue;
      }
      this.attachments = [...this.attachments, file];
    }
  }

  removeAttachment(file: File): void {
    this.attachments = this.attachments.filter(f => f !== file);
  }

  removeAttachmentAria(name: string): string {
    return $localize`:@@capa.open.attachment-remove-aria:Retirer ${name}:name:`;
  }

  /** Taille lisible, en Ko ou Mo selon l'ordre de grandeur. */
  formatSize(bytes: number): string {
    return bytes >= 1024 * 1024
      ? `${(bytes / (1024 * 1024)).toFixed(1)} Mo`
      : `${Math.max(1, Math.round(bytes / 1024))} Ko`;
  }

  /**
   * Dépose les pièces une à une sur le dossier créé.
   *
   * <p>Un échec de dépôt ne détruit pas le dossier et ne bloque pas la
   * fermeture : le dossier, lui, est bien créé. On le dit, et les pièces
   * manquantes se rejoignent depuis la fiche.
   */
  private uploadAttachments(opened: CapaOpened): Observable<CapaOpened> {
    if (this.attachments.length === 0) {
      return of(opened);
    }
    this.uploaded = 0;
    return from(this.attachments).pipe(
      concatMap(file =>
        this.capa.uploadEvidence(opened.capaId, file).pipe(
          tap(() => this.uploaded++),
          catchError(err => {
            // eslint-disable-next-line no-console
            console.warn('[capa-create] uploadEvidence failed', err?.status, err?.error?.type);
            return of(null);
          })
        )
      ),
      toArray(),
      map(() => opened)
    );
  }

  /** Le message dit ce qui est réellement joint, pas ce qui était prévu. */
  private doneMessage(): string {
    if (this.isDefineAction) {
      return $localize`:@@capa.open.action-defined:Action définie.`;
    }
    const total = this.attachments.length;
    if (total === 0) {
      return $localize`:@@capa.open.success:CAPA créée.`;
    }
    if (this.uploaded === total) {
      return $localize`:@@capa.open.success-with-evidence:CAPA créée, pièces jointes déposées.`;
    }
    return $localize`:@@capa.open.success-partial-evidence:CAPA créée, mais des pièces n'ont pas pu être déposées — reprends-les depuis la fiche.`;
  }

  cancel(): void {
    this.dialogRef.close();
  }
}

/** Un intitulé fait d'espaces n'est pas un intitulé. */
function notBlank(control: AbstractControl): ValidationErrors | null {
  return typeof control.value === 'string' && control.value.length > 0 && control.value.trim().length === 0
    ? { required: true }
    : null;
}

/** Une échéance déjà passée ferait naître le dossier en retard. */
function notInPast(control: AbstractControl): ValidationErrors | null {
  const v = control.value;
  return typeof v === 'string' && v !== '' && v < localIsoDate(new Date()) ? { past: true } : null;
}

/** La date du jour au fuseau du navigateur, au format d'un `input type=date`. */
export function localIsoDate(d: Date): string {
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const dd = String(d.getDate()).padStart(2, '0');
  return `${d.getFullYear()}-${mm}-${dd}`;
}
