import { HttpResponse } from '@angular/common/http';
import { Component, EventEmitter, Input, OnDestroy, OnInit, Output } from '@angular/core';
import { FormControl } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Subscription, of } from 'rxjs';
import { catchError, map } from 'rxjs/operators';

import { AuthService } from '../../../../core/auth/auth.service';
import { AuthzService } from '../../../../core/authz/authz.service';
import { DirectoryUser } from '../../../../core/directory/directory.types';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { ConfirmDialogComponent } from '../../../../shared/ui/confirm-dialog/confirm-dialog.component';
import {
  CapaCreateDialogComponent,
  CapaCreateDialogData,
  CapaOpened
} from '../../../capa/pages/capa-create-dialog/capa-create-dialog.component';
import { CapaService } from '../../../capa/capa.service';
import { CapaActionStatus, CapaCaseResponse } from '../../../capa/capa.types';
import { IshikawaService } from '../../../ishikawa/ishikawa.service';
import { DmaicService } from '../../dmaic.service';
import { DmaicPhase } from '../../dmaic.types';
import {
  PokaYokeCreateDialogComponent,
  PokaYokeCreateDialogData,
  PokaYokeCreated
} from '../pokayoke-create-dialog/pokayoke-create-dialog.component';
import {
  DmaicReportQuestionsDialogComponent,
  ReportPhase,
  ReportQuestionsDialogData
} from '../dmaic-report-questions-dialog/dmaic-report-questions-dialog.component';
import {
  ANSWER_TYPE_LABEL,
  BRANCH_TEXT,
  PHASE_TEXT,
  SECTION_TEXT,
  SectionText,
  TOPIC_LABEL,
  actionStatusLabel,
  answerLabel
} from '../../resolution/dmaic-resolution.labels';
import { DmaicResolutionService } from '../../resolution/dmaic-resolution.service';
import {
  ACTION_STATUSES,
  ActionStatus,
  ATTACHMENTS_PER_PHASE,
  ATTACHMENT_TYPES,
  ANSWER_CHOICES,
  ActionLine,
  AnswerCode,
  DEFINE_TOPICS,
  DefineTopic,
  PHOTO_TYPES,
  RESOLUTION_LIMITS,
  ResolutionContent,
  ResolutionSheet,
  SHEET_SECTIONS,
  SheetPhoto,
  SheetQuestion,
  SheetSection,
  WHY_BRANCHES,
  WhyBranch,
  WhyChain,
  emptyContent
} from '../../resolution/dmaic-resolution.types';

interface TopicGroup {
  topic: DefineTopic | null;
  label: string | null;
  questions: SheetQuestion[];
}

interface IshikawaOption {
  id: string;
  label: string;
}

/**
 * La fiche de résolution d'un projet DMAIC (ADR 0101) : le classeur client à
 * l'écran, d'un seul tenant. Réclamation, questionnaire de chaque phase et sa
 * synthèse, 5 pourquoi, plan d'actions, photos et pièces jointes. Les phases se
 * lisent une à une, depuis le bandeau : on ouvre celles que le projet a
 * atteintes, et on y revient pour les corriger ; les suivantes restent fermées.
 *
 * <p>La fiche se tient en brouillon et s'enregistre d'un bloc. Les photos, elles,
 * partent tout de suite : un fichier n'attend pas un bouton. Le rapport client
 * reprend la fiche ENREGISTRÉE, d'où son bouton éteint tant qu'il reste des
 * changements.
 *
 * <p>Sans l'action `dmaic.manage`, la fiche se lit sans se modifier.
 */
@Component({
  selector: 'qos-dmaic-resolution',
  templateUrl: './dmaic-resolution.component.html',
  styleUrls: ['./dmaic-resolution.component.scss'],
  standalone: false
})
export class DmaicResolutionComponent implements OnInit, OnDestroy {

  @Input({ required: true }) projectId!: string;
  /** Le problème de la charte : il devient l'effet du diagramme d'Ishikawa créé depuis la fiche. */
  @Input() problemStatement: string | null = null;
  /** Le titre du projet : la référence d'une étude SPC créée depuis la fiche. */
  @Input() projectTitle: string | null = null;
  /** Les limites de spécification du projet, reprises par une étude SPC. */
  @Input() spec: { lsl: number | null; usl: number | null } | null = null;

  /**
   * Le projet est clos.
   *
   * <p>L'en-tête passe alors au vert. Ce n'est pas une décoration : une fiche
   * close se lit, se cite et s'exporte longtemps après, et rien d'autre ne
   * disait d'un coup d'œil qu'on regarde un dossier terminé plutôt qu'un
   * dossier en cours — la lecture seule, elle, se confond avec un simple
   * défaut de droits.
   */
  @Input() projectClosed = false;

  /** La phase où en est le projet : on ouvre les phases jusqu'à elle, pas au-delà. */
  @Input()
  set projectPhase(phase: DmaicPhase | null) {
    const next = phase ?? 'DEFINE';
    const advanced = next !== this.currentPhase;
    this.currentPhase = next;
    if (advanced) this.view = next;
    this.emitMissing();
  }

  /**
   * Ce qui manque, dans la fiche ENREGISTRÉE, pour passer à la phase suivante :
   * le serveur refuse d'avancer tant que la liste n'est pas vide.
   */
  @Output() readonly missingChange = new EventEmitter<string[]>();

  /**
   * La fiche vient d'être enregistrée : l'écran qui l'héberge doit se relire.
   *
   * <p>Le serveur CLÔT LE PROJET de lui-même dès que la fiche ne retient plus
   * rien — questionnaire complet, actions toutes à 100 %. Il le fait à
   * l'enregistrement, et la réponse de l'enregistrement ne porte que la fiche :
   * l'en-tête du projet gardait donc « en cours », son rail restait à la phase
   * d'avant, et le bouton « Avancer » continuait d'être proposé. La clôture
   * avait bien eu lieu, et seul un rechargement complet la montrait — on
   * croyait qu'elle n'existait pas.
   */
  @Output() readonly enregistre = new EventEmitter<void>();

  /**
   * Un detrompeur vient d'etre inscrit et deploye sur le projet.
   *
   * <p>Sans cette sortie, l'inscription annoncait « deploye sur ce projet »
   * et la page hote n'en savait rien : sa carte des detrompeurs restait a
   * zero jusqu'au prochain rechargement complet. Le message disait donc vrai
   * tandis que l'ecran le dementait.
   */
  @Output() readonly detrompeurInscrit = new EventEmitter<void>();

  readonly phases: readonly DmaicPhase[] = ['DEFINE', 'MEASURE', 'ANALYZE', 'IMPROVE', 'CONTROL'];
  currentPhase: DmaicPhase = 'DEFINE';
  /** La phase affichée. */
  view: DmaicPhase = 'DEFINE';
  missingSaved: string[] = [];
  /**
   * Les questions et synthèses à renseigner, signalées en rouge après une
   * tentative d'avancer. Vides tant que personne n'a essayé : un formulaire
   * rouge à l'ouverture reproche à l'utilisateur de ne pas avoir commencé.
   */
  missingCodes = new Set<string>();
  missingSummaries = new Set<SheetSection>();
  readonly attachmentAccept = ATTACHMENT_TYPES.join(',');

  readonly limits = RESOLUTION_LIMITS;
  readonly branches = WHY_BRANCHES;
  readonly actionStatuses = ACTION_STATUSES;
  readonly photoSlots = Array.from({ length: RESOLUTION_LIMITS.photoSlots }, (_, i) => i + 1);
  readonly photoAccept = PHOTO_TYPES.join(',');
  readonly branchText = BRANCH_TEXT;
  readonly answerTypeLabel = ANSWER_TYPE_LABEL;
  readonly answerLabel = answerLabel;
  readonly actionStatusLabel = actionStatusLabel;
  readonly reportDirtyHint = $localize`:@@dmaic.res.report-dirty:Enregistrez la fiche : le rapport reprend ce qui est enregistré.`;

  sheet: ResolutionSheet | null = null;
  draft: ResolutionContent = emptyContent();
  sections: SheetSection[] = [];
  private groups: Partial<Record<SheetSection, TopicGroup[]>> = {};
  ishikawas: IshikawaOption[] = [];
  /** Les remarques des photos en cours de frappe, par emplacement. */
  remarks: Record<number, string> = {};
  teamIds: string[] = [];
  readonly teamPicker = new FormControl<string | null>(null);

  loading = false;
  failed = false;
  saving = false;
  downloading = false;
  /** L'inscription en cours à la bibliothèque, par rang d'action. */
  readonly inscribing = new Set<number>();
  creatingIshikawa = false;
  canEdit = false;
  readonly photoBusy = new Set<number>();

  private savedJson = '';
  private readonly subs = new Subscription();

  constructor(
    private readonly svc: DmaicResolutionService,
    private readonly ishikawa: IshikawaService,
    private readonly dmaic: DmaicService,
    private readonly auth: AuthService,
    private readonly authz: AuthzService,
    private readonly dialog: MatDialog,
    private readonly snack: MatSnackBar,
    private readonly capa: CapaService
  ) {}

  ngOnInit(): void {
    this.subs.add(this.authz.can('dmaic.manage').subscribe(ok => {
      this.canEdit = ok;
      if (ok) this.teamPicker.enable(); else this.teamPicker.disable();
    }));
    this.subs.add(this.ishikawa.listDiagrams(0, 50).pipe(
      map(page => page.content.map(d => ({ id: d.id, label: d.problemStatement }))),
      catchError(() => of([] as IshikawaOption[]))
    ).subscribe(list => (this.ishikawas = list)));
    this.load();
  }

  ngOnDestroy(): void {
    this.subs.unsubscribe();
  }

  load(): void {
    this.loading = true;
    this.failed = false;
    this.svc.sheet(this.projectId).subscribe({
      next: s => {
        this.loading = false;
        this.take(s);
      },
      error: err => {
        this.loading = false;
        this.failed = true;
        this.fail(err, $localize`:@@dmaic.res.load-failed:La fiche de résolution n'a pas pu être chargée.`);
      }
    });
  }

  // ---------- Lecture du paramétrage ----------

  sectionText(s: SheetSection): SectionText { return SECTION_TEXT[s]; }

  questionsOf(section: SheetSection): SheetQuestion[] {
    return this.sheet?.settings.questions.filter(q => q.section === section) ?? [];
  }

  /**
   * Les groupes sont calculés une fois, au chargement de la fiche : rendre des
   * objets neufs à chaque détection ferait recréer par `*ngFor` chaque question
   * et son `ngModel`, dont l'écriture différée relance la détection, sans fin.
   */
  groupsOf(section: SheetSection): TopicGroup[] {
    return this.groups[section] ?? [];
  }

  /** « Définir » se range en rubriques Quoi, Qui… ; les autres phases forment un seul groupe. */
  private buildGroups(section: SheetSection): TopicGroup[] {
    const questions = this.questionsOf(section);
    if (section !== 'DEFINE') return questions.length ? [{ topic: null, label: null, questions }] : [];
    const groups: TopicGroup[] = DEFINE_TOPICS
      .map(t => ({ topic: t as DefineTopic | null, label: TOPIC_LABEL[t] as string | null, questions: questions.filter(q => q.topic === t) }))
      .filter(g => g.questions.length);
    const loose = questions.filter(q => !q.topic);
    return loose.length ? [...groups, { topic: null, label: null, questions: loose }] : groups;
  }

  choicesOf(q: SheetQuestion): readonly AnswerCode[] { return ANSWER_CHOICES[q.answerType]; }

  summaryOf(section: SheetSection): string | null { return summaryIn(this.draft, section); }

  setSummary(section: SheetSection, value: string): void {
    if (value.trim() !== '' && this.missingSummaries.delete(section)) {
      this.missingSummaries = new Set(this.missingSummaries);
    }
    switch (section) {
      case 'MEASURE': this.draft.measureSummary = value; break;
      case 'CONTAIN': this.draft.containmentMeasures = value; break;
      case 'ANALYZE': this.draft.rootCause = value; break;
      case 'IMPROVE': this.draft.retainedSolutions = value; break;
      case 'CONTROL': this.draft.surveillancePlan = value; break;
    }
  }

  get severities() { return this.sheet?.settings.severities ?? []; }
  get failureTypes() { return this.sheet?.settings.failureTypes ?? []; }

  // ---------- Phases ----------

  phaseIndex(phase: DmaicPhase): number { return this.phases.indexOf(phase); }
  phaseLetter(phase: DmaicPhase): string { return PHASE_TEXT[phase].letter; }
  phaseLabel(phase: DmaicPhase): string { return PHASE_TEXT[phase].label; }

  /** On n'ouvre qu'une phase déjà atteinte. */
  show(phase: DmaicPhase): void {
    if (this.phaseIndex(phase) <= this.phaseIndex(this.currentPhase)) this.view = phase;
  }

  /** Les parties de la fiche que couvre une phase : « Analyser » contient et analyse. */
  sectionsOf(phase: DmaicPhase): SheetSection[] {
    return PHASE_SECTIONS[phase].filter(s => this.sections.includes(s));
  }

  askedIn(phase: DmaicPhase): number {
    return this.sectionsOf(phase)
      .reduce((n, s) => n + this.questionsOf(s).length + (SECTION_TEXT[s].summaryRequired ? 1 : 0), 0);
  }

  answeredIn(phase: DmaicPhase): number {
    return this.askedIn(phase) - missingOf(this.sheet, this.draft, this.sectionsOf(phase)).length;
  }

  /**
   * Ce qui reste à renseigner dans la phase AFFICHEE, et non dans la seule
   * phase en cours.
   *
   * <p>Le compte ne s'obtenait qu'après un « Avancer » refusé, et seulement
   * pour la phase courante : en rouvrant une phase déjà franchie, ou en
   * ouvrant la phase courante sans avoir encore essayé d'avancer, rien ne
   * disait ce qui manquait. Ici, chaque phase montre son reste, en permanence.
   */
  get pendingInView(): number {
    return missingOf(this.sheet, this.draft, this.sectionsOf(this.view)).length;
  }

  /** Vrai quand cette question bloque encore l'avancement de sa phase. */
  pending(q: SheetQuestion): boolean {
    return (this.draft.answers[q.code] ?? '').trim() === '';
  }

  /** Vrai quand la synthèse exigée par cette partie n'est pas encore écrite. */
  pendingSummary(section: SheetSection): boolean {
    if (!SECTION_TEXT[section].summaryRequired) return false;
    // Le confinement se tient par sa synthèse OU par une action de confinement.
    if (section === 'CONTAIN' && this.draft.actions.some(a => a.containment)) return false;
    return (this.summaryOf(section) ?? '').trim() === '';
  }

  /** Les cinq emplacements de pièces jointes de la phase affichée : 11-15 pour Définir… */
  get attachmentSlots(): number[] {
    const base = (this.phaseIndex(this.view) + 1) * 10;
    return Array.from({ length: ATTACHMENTS_PER_PHASE }, (_, i) => base + i + 1);
  }

  isImage(type: string): boolean { return PHOTO_TYPES.includes(type); }

  attachmentAlt(slot: number): string {
    return $localize`:@@dmaic.res.attachment.alt:Document ${slot % 10}:rank:`;
  }

  /** Ce que reprend une étude SPC créée depuis la fiche : la pièce et les limites du projet. */
  get studyParams(): Record<string, string> {
    const params: Record<string, string> = { dmaic: this.projectId };
    if (this.projectTitle) params['ref'] = this.projectTitle;
    if (this.spec?.lsl !== null && this.spec?.lsl !== undefined) params['lsl'] = String(this.spec.lsl);
    if (this.spec?.usl !== null && this.spec?.usl !== undefined) params['usl'] = String(this.spec.usl);
    return params;
  }

  /**
   * Signale en rouge ce qu'il reste à renseigner dans la phase en cours, et
   * amène l'utilisateur sur le premier champ concerné.
   *
   * <p>Appelée quand on a cliqué « Avancer » alors que la phase n'est pas
   * complète. Un bouton simplement éteint laissait chercher : la page peut
   * compter trente questions, et rien ne disait lesquelles.
   *
   * @return vrai s'il manque quelque chose
   */
  markMissing(): boolean {
    this.view = this.currentPhase;
    const codes = new Set<string>();
    const sums = new Set<SheetSection>();
    for (const s of this.sectionsOf(this.currentPhase)) {
      for (const q of this.questionsOf(s)) {
        if ((this.draft.answers[q.code] ?? '').trim() === '') codes.add(q.code);
      }
      // Le confinement se tient par sa synthèse OU par une action de confinement.
      const confine = s === 'CONTAIN' && this.draft.actions.some(a => a.containment);
      if (SECTION_TEXT[s].summaryRequired && (summaryIn(this.draft, s) ?? '').trim() === '' && !confine) {
        sums.add(s);
      }
    }
    this.missingCodes = codes;
    this.missingSummaries = sums;
    // Hors du rendu en cours : le parent appelle depuis son propre cycle (NG0100).
    queueMicrotask(() => this.focusFirstMissing());
    return codes.size > 0 || sums.size > 0;
  }

  /** Le premier champ rouge, amené à l'écran et prêt à la frappe. */
  private focusFirstMissing(): void {
    const premier = document.querySelector<HTMLElement>('.question--manque, .synthese--manque');
    if (!premier) return;
    premier.scrollIntoView({ block: 'center', behavior: 'smooth' });
    premier.querySelector<HTMLElement>('textarea, input, button')?.focus({ preventScroll: true });
  }

  /** Une réponse donnée éteint son rouge : le signal suit la saisie. */
  private clearMissing(code: string): void {
    if (this.missingCodes.delete(code)) this.missingCodes = new Set(this.missingCodes);
  }

  private emitMissing(): void {
    if (!this.sheet) return;
    const missing = missingOf(this.sheet, this.sheet.content, this.sectionsOf(this.currentPhase));
    this.missingSaved = missing;
    // Hors du rendu en cours : le parent lit la liste dans le même cycle (NG0100).
    queueMicrotask(() => this.missingChange.emit(missing));
  }

  // ---------- Réponses ----------

  answerOf(code: string): string { return this.draft.answers[code] ?? ''; }

  setAnswer(code: string, value: string | null): void {
    const answers = { ...this.draft.answers };
    if (value === null || value.trim() === '') {
      delete answers[code];
    } else {
      answers[code] = value;
      this.clearMissing(code);
    }
    this.draft.answers = answers;
  }

  /** Recliquer le choix retenu l'efface : une réponse fermée se retire comme elle se donne. */
  toggleAnswer(code: string, choice: AnswerCode): void {
    if (!this.canEdit) return;
    this.setAnswer(code, this.draft.answers[code] === choice ? null : choice);
  }

  // ---------- Personnes ----------

  onOwner(user: DirectoryUser | null): void {
    this.draft.problemOwner = user ? { accountId: user.accountId, name: user.displayName } : null;
  }

  addTeam(user: DirectoryUser | null): void {
    if (!user) return;
    if (!this.teamIds.includes(user.accountId) && this.draft.team.length < RESOLUTION_LIMITS.team) {
      this.draft.team = [...this.draft.team, { accountId: user.accountId, name: user.displayName }];
      this.syncTeamIds();
    }
    queueMicrotask(() => this.teamPicker.setValue(null));
  }

  removeTeam(accountId: string): void {
    this.draft.team = this.draft.team.filter(p => p.accountId !== accountId);
    this.syncTeamIds();
  }

  onResponsible(line: ActionLine, user: DirectoryUser | null): void {
    line.responsible = user ? { accountId: user.accountId, name: user.displayName } : null;
  }

  // ---------- 5 pourquoi ----------

  chainsOf(branch: WhyBranch): WhyChain[] { return this.draft.whys.filter(c => c.branch === branch); }

  get canAddChain(): boolean { return this.draft.whys.length < RESOLUTION_LIMITS.chains; }

  addChain(branch: WhyBranch): void {
    if (!this.canAddChain) return;
    this.draft.whys = [...this.draft.whys, { branch, cause: null, whys: [''], rootCause: false, action: null }];
  }

  removeChain(chain: WhyChain): void { this.draft.whys = this.draft.whys.filter(c => c !== chain); }

  addWhy(chain: WhyChain): void {
    if (chain.whys.length < RESOLUTION_LIMITS.whysPerChain) chain.whys = [...chain.whys, ''];
  }

  removeWhy(chain: WhyChain, index: number): void { chain.whys = chain.whys.filter((_, i) => i !== index); }

  setWhy(chain: WhyChain, index: number, value: string): void {
    chain.whys = chain.whys.map((w, i) => (i === index ? value : w));
  }

  // ---------- Plan d'actions ----------

  get canAddAction(): boolean { return this.draft.actions.length < RESOLUTION_LIMITS.actions; }

  /** Le plan d'actions de la phase Améliorer. */
  get improveActions(): ActionLine[] { return this.draft.actions.filter(a => !a.containment); }

  /** Les actions de confinement, tenues dans la phase Analyser. */
  get containmentActions(): ActionLine[] { return this.draft.actions.filter(a => a.containment); }

  /**
   * Une action naît de sa CAPA : la fenêtre « Nouvelle CAPA » s'ouvre aussitôt,
   * et la ligne reprend ce qui y a été saisi (intitulé, responsable, échéance)
   * avec le lien vers le dossier. La fiche s'enregistre dans la foulée, pour que
   * ce lien ne se perde pas. Fermer la fenêtre n'ajoute rien.
   */
  addAction(containment = false): void {
    if (!this.canEdit || !this.canAddAction) return;
    const project = this.projectTitle ?? this.sheet?.projectTitle ?? '';
    const data: CapaCreateDialogData = {
      // L'ORIGINE EST LE PROJET DMAIC, et non « Détection interne » : celle-ci
      // n'adosse le dossier à aucun registre, sa référence se tape à la main,
      // et le dossier ouvert ainsi reste orphelin du projet qui l'a fait
      // naître — la raison même pour laquelle elle n'est plus proposée.
      source: {
        type: 'DMAIC_PROJECT',
        reference: project || 'DMAIC',
        // L'identifiant EN PLUS du titre : c'est lui qui tient le renvoi du
        // dossier vers ce projet, un titre se corrigeant.
        dmaicProjectId: this.projectId
      },
      prefill: {
        // La NATURE proposée suit la place de l'action : une action de la phase
        // Analyser endigue, une action du plan d'amélioration corrige. Le dossier
        // ouvert reste correctif dans les deux cas — c'est la fenêtre CAPA qui
        // s'en charge —, sans quoi il ne se clôturerait jamais.
        type: containment ? 'CONTAINMENT' : 'CORRECTIVE',
        description: containment
          ? $localize`:@@dmaic.res.capa-containment-description:Action de confinement du projet DMAIC « ${project}:project: ».`
          : $localize`:@@dmaic.res.capa-description:Action du plan d'actions DMAIC « ${project}:project: ».`
      }
    };
    this.dialog.open<CapaCreateDialogComponent, CapaCreateDialogData, CapaOpened>(CapaCreateDialogComponent, {
      data, autoFocus: 'first-tabbable', restoreFocus: true, panelClass: 'qos-dialog-panel'
    }).afterClosed().subscribe(opened => {
      if (!opened) return;
      const saisie = opened.action;
      this.draft.actions = [...this.draft.actions, {
        createdOn: new Date().toISOString().slice(0, 10),
        action: saisie?.title ?? null,
        responsible: saisie?.ownerId ? { accountId: saisie.ownerId, name: saisie.ownerName || saisie.ownerId } : null,
        status: 'OPEN', plannedOn: saisie?.dueDate ?? null, doneOn: null, percent: 0, notes: null,
        capaId: opened.capaId, containment,
        // Recopiées du dossier : le rapport client les lit en colonne.
        nature: saisie?.nature ?? (containment ? 'CONTAINMENT' : 'CORRECTIVE'),
        criticity: saisie?.criticity ?? null
      }];
      this.save();
    });
  }

  removeAction(line: ActionLine): void { this.draft.actions = this.draft.actions.filter(a => a !== line); }

  // ---------- Le statut d'une action vient de SA CAPA ----------

  /**
   * Les dossiers CAPA des lignes de la fiche, lus à l'ouverture.
   *
   * <p>Le statut d'une ligne et celui de son dossier vivaient côte à côte sans
   * se parler : on pouvait lire « À faire » sur la fiche du projet et « Faite »
   * sur le dossier, ou l'inverse, et rien ne disait lequel croire. Le dossier
   * décide — c'est lui qui porte le travail, sa trace et sa preuve (ADR 0117 :
   * le statut d'un dossier se déduit de ses actions). La fiche le recopie.
   */
  capas = new Map<string, CapaCaseResponse>();
  /** Les lignes dont l'action du dossier est en train de changer de statut. */
  moving = new Set<string>();

  /** Le dossier d'une ligne, quand il est connu. */
  caseOf(line: ActionLine): CapaCaseResponse | null {
    return (line.capaId && this.capas.get(line.capaId)) || null;
  }

  /** L'action unique du dossier : une CAPA = une action. */
  private actionOf(c: CapaCaseResponse) {
    return c.actions?.length === 1 ? c.actions[0] : null;
  }

  /** Vrai dès que la ligne tient son statut de son dossier : il ne se choisit plus ici. */
  statusFromCapa(line: ActionLine): boolean { return !!this.caseOf(line); }

  /**
   * Le statut à afficher : celui du DOSSIER quand il y en a un, sinon celui de
   * la ligne. Lire la ligne aurait montré l'état du dernier enregistrement,
   * que le dossier a pu démentir depuis — c'est précisément la divergence
   * qu'on corrige.
   */
  displayStatus(line: ActionLine): ActionStatus {
    const c = this.caseOf(line);
    return c ? this.statusOf(c) : line.status;
  }

  /** Le statut du dossier, traduit dans les codes de la fiche. */
  private statusOf(c: CapaCaseResponse): ActionStatus {
    switch (c.status) {
      case 'IN_PROGRESS': return 'IN_PROGRESS';
      case 'RESOLVED': return 'IN_REVIEW';
      // Un dossier refusé ne produira rien : la ligne se lit comme close, et
      // c'est le dossier qu'on ouvre pour en savoir la raison.
      case 'CLOSED': case 'REJECTED': return 'CLOSED';
      default: return 'OPEN';
    }
  }

  /** « Démarrer » se propose tant que l'action du dossier n'a pas commencé. */
  canStart(line: ActionLine): boolean {
    const c = this.caseOf(line);
    return this.canEdit && !!c && this.actionOf(c)?.status === 'PENDING'
      && !this.moving.has(line.capaId!);
  }

  /** « Terminer » se propose tant que l'action du dossier n'est pas faite. */
  canComplete(line: ActionLine): boolean {
    const c = this.caseOf(line);
    const st = c ? this.actionOf(c)?.status : undefined;
    return this.canEdit && !!st && st !== 'DONE' && !this.moving.has(line.capaId!);
  }

  /**
   * « Rouvrir » se propose APRÈS la clôture : une action terminée trop vite se
   * reprend, et c'est son dossier qui se rouvre, une CAPA ne portant qu'une
   * action (ADR 0135). Un dossier REJETÉ n'y figure pas : la décision a été de
   * ne pas traiter, il n'y a rien à reprendre.
   *
   * <p>Rouvrir un dossier né d'un projet DMAIC remet le projet en cours s'il
   * s'était refermé : c'est le serveur qui s'en charge, la fiche d'un projet
   * clos ne s'éditant pas.
   */
  canReopen(line: ActionLine): boolean {
    const c = this.caseOf(line);
    return this.canEdit && !!c && (c.status === 'CLOSED' || c.status === 'RESOLVED')
      && !this.moving.has(line.capaId!);
  }

  startAction(line: ActionLine): void { this.moveAction(line, 'IN_PROGRESS'); }

  completeAction(line: ActionLine): void { this.moveAction(line, 'DONE'); }

  /** Rouvre le dossier de la ligne, puis relit ce qu'il en dit. */
  reopenAction(line: ActionLine): void {
    const c = this.caseOf(line);
    if (!this.canReopen(line) || !c) return;
    this.moving = new Set([...this.moving, c.id]);
    this.subs.add(this.capa.reopenCase(c.id).subscribe({
      next: () => this.reloadCase(c.id, line),
      error: err => {
        this.moving = new Set([...this.moving].filter(x => x !== c.id));
        this.snack.open(
          safeErrorMessage(err, $localize`:@@nc.8d.reopen-error:L'action n'a pas pu être rouverte.`),
          $localize`:@@common.close:Fermer`, { duration: 4000 });
      }
    }));
  }

  /**
   * Fait avancer l'action DANS SON DOSSIER, puis réaligne la ligne.
   *
   * <p>L'écriture passe par la route du module CAPA : ses règles, sa trace et
   * ses droits restent chez lui. La fiche ne fait que relire ce qu'il répond,
   * et l'enregistrer pour que le rapport client le porte aussi.
   */
  private moveAction(line: ActionLine, target: CapaActionStatus): void {
    const c = this.caseOf(line);
    const action = c ? this.actionOf(c) : null;
    if (!this.canEdit || !c || !action || this.moving.has(c.id)) return;
    this.moving = new Set([...this.moving, c.id]);
    this.subs.add(this.capa.updateAction(c.id, action.id, { status: target }).subscribe({
      next: () => this.reloadCase(c.id, line),
      error: err => {
        this.moving = new Set([...this.moving].filter(x => x !== c.id));
        this.snack.open(
          safeErrorMessage(err, $localize`:@@capa.detail.action-advance-error:Mise à jour de l'action impossible.`),
          $localize`:@@common.close:Fermer`, { duration: 4000 });
      }
    }));
  }

  /**
   * Relit le dossier et REMET LA LIGNE D'ACCORD AVEC LUI, dans les deux sens.
   *
   * <p>Une action faite vaut 100 %, et le jour en est connu : le rapport
   * client lit ces deux colonnes, pas le dossier. Une action qui n'est PLUS
   * faite les rend — sans quoi une action rouverte garderait ses 100 % et sa
   * date de clôture, et le projet se refermerait tout seul sur une action
   * redevenue à traiter. Le serveur tient la même règle à la lecture ; on
   * l'écrit ici pour que l'écran ne mente pas en attendant le rechargement.
   */
  private reloadCase(capaId: string, line: ActionLine): void {
    this.subs.add(this.capa.getCase(capaId).subscribe({
      next: dossier => {
        this.capas.set(capaId, dossier);
        this.moving = new Set([...this.moving].filter(x => x !== capaId));
        this.align(line, dossier);
        const faite = this.actionOf(dossier)?.status === 'DONE';
        if (faite) {
          line.percent = 100;
          line.doneOn = line.doneOn
            ?? this.actionOf(dossier)?.completedAt?.slice(0, 10)
            ?? new Date().toISOString().slice(0, 10);
        } else {
          line.doneOn = null;
          if (line.percent >= 100) {
            line.percent = 0;
          }
        }
        this.save();
      },
      error: () => {
        this.moving = new Set([...this.moving].filter(x => x !== capaId));
        // Le dossier a bien bougé ; seule sa relecture a échoué. On n'invente
        // pas son état : la ligne garde le sien jusqu'au prochain chargement.
        this.snack.open($localize`:@@dmaic.res.capa-reload-failed:L'action a changé dans son dossier ; la fiche n'a pas pu le relire.`,
          $localize`:@@common.close:Fermer`, { duration: 4000 });
      }
    }));
  }

  /** La ligne reprend le statut de son dossier. */
  private align(line: ActionLine, dossier: CapaCaseResponse): void {
    line.status = this.statusOf(dossier);
  }

  /** Relit les dossiers des lignes de la fiche, et aligne chaque statut sur le sien. */
  /**
   * Lit les dossiers des actions liées, et RIEN DE PLUS.
   *
   * <p>Elle alignait aussi le brouillon sur ce qu'elle lisait. La fiche se
   * déclarait alors « modifiée » dès son ouverture, ce qui éteignait le bouton
   * « Rapport client » sous une aide qui parlait de changements non
   * enregistrés — y compris pour un lecteur qui n'a pas le droit d'enregistrer,
   * et qui ne pouvait donc rien y faire. Le statut affiché se prend au dossier
   * ({@link displayStatus}) ; le brouillon ne bouge qu'au geste de
   * l'utilisateur, qui l'enregistre dans la foulée.
   */
  private loadCapas(): void {
    const ids = [...new Set(this.draft.actions
      .map(a => a.capaId)
      .filter((id): id is string => !!id))];
    for (const id of ids) {
      this.subs.add(this.capa.getCase(id).subscribe({
        next: dossier => this.capas.set(id, dossier),
        // Un dossier illisible laisse la ligne sur son propre statut : mieux
        // vaut le dernier connu qu'un blanc.
        error: () => undefined
      }));
    }
  }

  /**
   * Ouvre une CAPA pour l'action : la fenêtre de création de la CAPA, préremplie
   * de l'action, du projet et de l'échéance. Le dossier créé alimente le registre
   * CAPA ; son lien est enregistré aussitôt avec la fiche.
   */
  openCapa(line: ActionLine): void {
    if (!this.canEdit || line.capaId || !line.action?.trim()) return;
    const data: CapaCreateDialogData = {
      source: { type: 'DMAIC_PROJECT', reference: this.projectTitle ?? this.sheet?.projectTitle ?? 'DMAIC' },
      prefill: {
        title: line.action.trim().slice(0, 200),
        description: $localize`:@@dmaic.res.capa-description:Action du plan d'actions DMAIC « ${this.projectTitle ?? this.sheet?.projectTitle ?? ''}:project: ».`,
        type: 'CORRECTIVE',
        dueDate: line.plannedOn ?? undefined
      }
    };
    this.dialog.open<CapaCreateDialogComponent, CapaCreateDialogData, CapaOpened>(CapaCreateDialogComponent, {
      data, autoFocus: 'first-tabbable', restoreFocus: true, panelClass: 'qos-dialog-panel'
    }).afterClosed().subscribe(opened => {
      if (!opened) return;
      line.capaId = opened.capaId;
      line.nature = opened.action?.nature ?? line.nature ?? 'CORRECTIVE';
      line.criticity = opened.action?.criticity ?? line.criticity ?? null;
      this.save();
    });
  }

  /**
   * Inscrire une action d'amélioration à la bibliothèque des détrompeurs.
   *
   * <p>Une action qui empêche l'erreur de se produire n'a pas à être réinventée
   * sur la ligne voisine : elle devient un dispositif de la bibliothèque du
   * client, que n'importe quel autre projet peut poser.
   *
   * <p>Le dispositif est déployé sur ce projet dans le même mouvement, et la
   * fiche n'a rien à enregistrer : l'origine du dispositif cite le projet et le
   * rang de l'action, et c'est cette citation qui tient le lien — une fiche
   * dont les lignes se renumérotent briserait un lien dur.
   */
  inscribePokaYoke(line: ActionLine, index: number): void {
    const texte = line.action?.trim();
    if (!this.canEdit || !texte || this.inscribing.has(index)) return;
    const data: PokaYokeCreateDialogData = {
      projectId: this.projectId,
      projectTitle: this.projectTitle ?? this.sheet?.projectTitle ?? '',
      action: texte,
      position: index + 1
    };
    this.dialog.open<PokaYokeCreateDialogComponent, PokaYokeCreateDialogData, PokaYokeCreated>(
      PokaYokeCreateDialogComponent,
      { data, autoFocus: 'first-tabbable', restoreFocus: true, panelClass: 'qos-dialog-panel' }
    ).afterClosed().subscribe(demande => {
      if (!demande) return;
      this.inscribing.add(index);
      this.dmaic.createDevice(demande).subscribe({
        next: d => {
          this.inscribing.delete(index);
          this.snack.open(
            $localize`:@@pokayoke.create.done:Détrompeur ${d.code}:code: inscrit à la bibliothèque et déployé sur ce projet.`,
            undefined, { duration: 5000 });
          // La page hote recharge ses affectations : c'est ce qui fait
          // apparaitre le dispositif que le message vient d'annoncer.
          this.detrompeurInscrit.emit();
        },
        error: err => {
          this.inscribing.delete(index);
          this.fail(err, $localize`:@@pokayoke.create.failed:Le détrompeur n'a pas pu être inscrit.`);
        }
      });
    });
  }

  // ---------- Brouillon ----------

  get dirty(): boolean {
    return !!this.sheet && JSON.stringify(clean(this.draft)) !== this.savedJson;
  }

  /** Ce qui empêche d'enregistrer, dit en clair ; vide si tout va bien. */
  get problems(): string[] {
    const p: string[] = [];
    const d = this.draft;
    if (d.openedOn && d.closedOn && d.closedOn < d.openedOn) {
      p.push($localize`:@@dmaic.res.problem.dates:La date de fermeture ne peut pas précéder la date de création.`);
    }
    if (d.actions.some(a => a.percent === null || a.percent < 0 || a.percent > 100 || !Number.isInteger(a.percent))) {
      p.push($localize`:@@dmaic.res.problem.percent:L'avancement d'une action est un nombre entier de 0 à 100.`);
    }
    if (d.actions.some(a => a.plannedOn && a.createdOn && a.plannedOn < a.createdOn)) {
      p.push($localize`:@@dmaic.res.problem.planned:Une action ne peut pas être prévue avant sa date de création.`);
    }
    return p;
  }

  discard(): void {
    if (this.sheet) this.take(this.sheet);
  }

  save(): void {
    if (!this.canEdit || !this.dirty || this.problems.length || this.saving) return;
    this.saving = true;
    this.svc.save(this.projectId, clean(this.draft)).subscribe({
      next: s => {
        this.saving = false;
        this.take(s);
        this.snack.open($localize`:@@dmaic.res.saved:Fiche de résolution enregistrée.`, undefined, { duration: 3000 });
        // Le projet a pu se clore du même geste : l'hôte relit son en-tête.
        this.enregistre.emit();
      },
      error: err => {
        this.saving = false;
        this.fail(err, $localize`:@@dmaic.res.save-failed:La fiche n'a pas pu être enregistrée.`);
      }
    });
  }

  // ---------- Ishikawa ----------

  /**
   * Crée le diagramme de la feuille « Fishbone » du classeur : les 6 M
   * (méthode, personnel, machine, matériel, mesures, environnement), le problème
   * du projet comme effet. Le lien est enregistré aussitôt avec la fiche.
   */
  createIshikawa(): void {
    const ownerId = this.auth.snapshot()?.userId;
    if (!this.canEdit || this.creatingIshikawa || !ownerId) return;
    this.creatingIshikawa = true;
    // LA TETE DU DIAGRAMME PORTE LE TITRE DU PROJET. Elle portait l'énoncé du
    // problème — une phrase longue, parfois absente, et alors remplacée par
    // « Problème du projet DMAIC », qui ne disait de quel projet. Le titre
    // nomme le projet d'un coup d'œil ; l'énoncé, lui, descend en description,
    // où le détail se lit sans encombrer l'arête.
    const titre = (this.projectTitle ?? this.sheet?.projectTitle ?? '').trim();
    const enonce = this.problemStatement?.trim();
    this.ishikawa.createDiagram({
      problemStatement: titre
        || enonce
        || $localize`:@@dmaic.res.ishikawa-default-effect:Problème du projet DMAIC`,
      description: enonce
        || $localize`:@@dmaic.res.ishikawa-description:Diagramme créé depuis la fiche de résolution DMAIC.`,
      mode: 'SIX_M',
      ownerId
    }).subscribe({
      next: d => {
        this.creatingIshikawa = false;
        this.ishikawas = [{ id: d.id, label: d.problemStatement }, ...this.ishikawas];
        this.draft.ishikawaId = d.id;
        this.save();
      },
      error: err => {
        this.creatingIshikawa = false;
        this.fail(err, $localize`:@@dmaic.res.ishikawa-create-failed:Le diagramme n'a pas pu être créé.`);
      }
    });
  }

  // ---------- Photos ----------

  photoAlt(slot: number): string { return $localize`:@@dmaic.res.photo.alt:Photo ${slot}:slot:`; }

  photoAt(slot: number): SheetPhoto | undefined { return this.sheet?.photos.find(p => p.slot === slot); }

  onFile(slot: number, event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file || !this.canEdit) return;
    const attachment = slot > RESOLUTION_LIMITS.photoSlots;
    if (!(attachment ? ATTACHMENT_TYPES : PHOTO_TYPES).includes(file.type)) {
      this.snack.open(attachment
        ? $localize`:@@dmaic.res.attachment.bad-type:Format refusé : image, PDF, Word, Excel ou PowerPoint uniquement.`
        : $localize`:@@dmaic.res.photo.bad-type:Format refusé : JPEG, PNG, GIF ou WEBP uniquement.`, undefined, { duration: 5000 });
      return;
    }
    if (file.size > RESOLUTION_LIMITS.photoBytes) {
      this.snack.open($localize`:@@dmaic.res.photo.too-big:La photo dépasse 10 Mo.`, undefined, { duration: 5000 });
      return;
    }
    this.photoBusy.add(slot);
    this.svc.uploadPhoto(this.projectId, slot, file, this.photoAt(slot)?.remark ?? null).subscribe({
      next: photo => {
        this.photoBusy.delete(slot);
        this.putPhoto(photo);
      },
      error: err => {
        this.photoBusy.delete(slot);
        // 503 : le stockage objet est éteint sur cette installation. Le message
        // générique des erreurs serveur laisserait croire à une panne passagère.
        if (err?.status === 503) {
          this.snack.open($localize`:@@dmaic.res.photo.storage-off:Le stockage des photos n'est pas disponible sur cette installation.`,
            undefined, { duration: 5000 });
          return;
        }
        this.fail(err, $localize`:@@dmaic.res.photo.upload-failed:La photo n'a pas pu être versée.`);
      }
    });
  }

  saveRemark(slot: number): void {
    const photo = this.photoAt(slot);
    const typed = (this.remarks[slot] ?? '').trim();
    if (!photo || !this.canEdit || typed === (photo.remark ?? '')) return;
    this.photoBusy.add(slot);
    this.svc.updateRemark(this.projectId, slot, typed || null).subscribe({
      next: updated => {
        this.photoBusy.delete(slot);
        this.putPhoto(updated);
      },
      error: err => {
        this.photoBusy.delete(slot);
        this.remarks[slot] = photo.remark ?? '';
        this.fail(err, $localize`:@@dmaic.res.photo.remark-failed:La remarque n'a pas pu être enregistrée.`);
      }
    });
  }

  removePhoto(slot: number): void {
    if (!this.canEdit) return;
    this.dialog.open(ConfirmDialogComponent, {
      data: {
        title: $localize`:@@dmaic.res.photo.delete-title:Retirer la photo ?`,
        message: $localize`:@@dmaic.res.photo.delete-message:La photo et sa remarque seront retirées de la fiche.`,
        confirmLabel: $localize`:@@dmaic.res.photo.delete:Retirer`,
        cancelLabel: $localize`:@@common.cancel:Annuler`,
        danger: true
      }
    }).afterClosed().subscribe(ok => {
      if (!ok) return;
      this.photoBusy.add(slot);
      this.svc.deletePhoto(this.projectId, slot).subscribe({
        next: () => {
          this.photoBusy.delete(slot);
          if (this.sheet) this.sheet = { ...this.sheet, photos: this.sheet.photos.filter(p => p.slot !== slot) };
          delete this.remarks[slot];
        },
        error: err => {
          this.photoBusy.delete(slot);
          this.fail(err, $localize`:@@dmaic.res.photo.delete-failed:La photo n'a pas pu être retirée.`);
        }
      });
    });
  }

  // ---------- Rapport client ----------

  /**
   * Avant d'extraire, on choisit les questions du rapport, phase par phase.
   * Renoncer n'extrait rien ; « Oui » partout donne le rapport complet.
   */
  downloadReport(): void {
    if (this.downloading || this.dirty || !this.sheet) return;
    const questions = this.sheet.settings.questions;
    const phases: ReportPhase[] = (Object.keys(PHASE_SECTIONS) as DmaicPhase[]).map(phase => ({
      key: phase,
      letter: PHASE_TEXT[phase].letter,
      title: PHASE_TEXT[phase].label,
      questions: PHASE_SECTIONS[phase]
        .flatMap(s => questions.filter(q => q.section === s))
        .map(q => ({ code: q.code, label: q.label }))
    }));
    this.dialog.open<DmaicReportQuestionsDialogComponent, ReportQuestionsDialogData, string[]>(
      DmaicReportQuestionsDialogComponent,
      { data: { phases }, autoFocus: 'first-tabbable', restoreFocus: true, panelClass: 'qos-dialog-panel' }
    ).afterClosed().subscribe(excluded => {
      if (excluded) this.fetchReport(excluded);
    });
  }

  private fetchReport(excluded: string[]): void {
    if (this.downloading) return;
    this.downloading = true;
    this.svc.claimReport(this.projectId, excluded).subscribe({
      next: response => {
        this.downloading = false;
        if (!response.body) {
          this.snack.open($localize`:@@dmaic.res.report-failed:Le rapport n'a pas pu être produit.`, undefined, { duration: 5000 });
          return;
        }
        saveAs(response.body, fileName(response) ?? 'rapport-client-dmaic.pdf');
      },
      error: err => {
        this.downloading = false;
        this.fail(err, $localize`:@@dmaic.res.report-failed:Le rapport n'a pas pu être produit.`);
      }
    });
  }

  trackByIndex(index: number): number { return index; }

  private take(s: ResolutionSheet): void {
    this.sheet = s;
    this.draft = withEditableWhys(structuredClone(s.content));
    this.savedJson = JSON.stringify(clean(s.content));
    this.sections = SHEET_SECTIONS.filter(sec => s.settings.questions.some(q => q.section === sec)
      || SECTION_TEXT[sec].summary !== null);
    this.groups = Object.fromEntries(this.sections.map(sec => [sec, this.buildGroups(sec)]));
    this.remarks = Object.fromEntries(s.photos.map(p => [p.slot, p.remark ?? '']));
    // Une fiche rechargée repart sans rouge : ce qui a été enregistré est à jour.
    this.missingCodes = new Set();
    this.missingSummaries = new Set();
    this.syncTeamIds();
    this.emitMissing();
    this.loadCapas();
  }

  private putPhoto(photo: SheetPhoto): void {
    if (!this.sheet) return;
    const photos = [...this.sheet.photos.filter(p => p.slot !== photo.slot), photo].sort((a, b) => a.slot - b.slot);
    this.sheet = { ...this.sheet, photos };
    this.remarks[photo.slot] = photo.remark ?? '';
  }

  private syncTeamIds(): void {
    this.teamIds = this.draft.team.map(p => p.accountId);
  }

  private fail(err: unknown, fallback: string): void {
    this.snack.open(safeErrorMessage(err, fallback), undefined, { duration: 5000 });
  }
}

/** Les parties de la fiche que couvre chaque phase du projet. */
const PHASE_SECTIONS: Readonly<Record<DmaicPhase, SheetSection[]>> = {
  DEFINE: ['DEFINE'],
  MEASURE: ['MEASURE'],
  ANALYZE: ['CONTAIN', 'ANALYZE'],
  IMPROVE: ['IMPROVE'],
  CONTROL: ['CONTROL']
};

/**
 * Les questions sans réponse et les synthèses vides de ces parties, par leur
 * libellé : la règle même du serveur, qui refuse d'avancer tant qu'il en reste.
 */
export function missingOf(sheet: ResolutionSheet | null, c: ResolutionContent, sections: SheetSection[]): string[] {
  if (!sheet) return [];
  const blank = (v: string | null | undefined) => (v ?? '').trim() === '';
  const out: string[] = [];
  for (const s of sections) {
    for (const q of sheet.settings.questions.filter(x => x.section === s)) {
      if (blank(c.answers[q.code])) out.push(q.label);
    }
    const label = SECTION_TEXT[s].summary;
    // Le confinement se tient par sa synthèse ou par une action de confinement.
    const confine = s === 'CONTAIN' && (c.actions ?? []).some(a => a.containment);
    if (SECTION_TEXT[s].summaryRequired && label && blank(summaryIn(c, s)) && !confine) out.push(label);
  }
  return out;
}

function summaryIn(c: ResolutionContent, section: SheetSection): string | null {
  switch (section) {
    case 'MEASURE': return c.measureSummary;
    case 'CONTAIN': return c.containmentMeasures;
    case 'ANALYZE': return c.rootCause;
    case 'IMPROVE': return c.retainedSolutions;
    case 'CONTROL': return c.surveillancePlan;
    default: return null;
  }
}

/** Une chaîne sans pourquoi s'ouvre avec un champ vide, prêt à la frappe. */
function withEditableWhys(c: ResolutionContent): ResolutionContent {
  c.whys = c.whys.map(w => ({ ...w, whys: w.whys.length ? w.whys : [''] }));
  return c;
}

const text = (v: string | null | undefined): string | null => {
  const t = (v ?? '').trim();
  return t === '' ? null : t;
};

/**
 * La fiche telle qu'elle part au serveur : textes rognés, vides devenus nuls,
 * pourquoi blancs retirés. Sert aussi à dire si le brouillon diffère de ce qui
 * est enregistré, sans qu'un espace en trop compte pour un changement.
 */
export function clean(c: ResolutionContent): ResolutionContent {
  const answers: Record<string, string> = {};
  for (const [code, value] of Object.entries(c.answers ?? {})) {
    const t = text(value);
    if (t !== null) answers[code] = t;
  }
  return {
    clientName: text(c.clientName),
    claimNumber: text(c.claimNumber),
    problemOwner: c.problemOwner ?? null,
    team: [...(c.team ?? [])],
    openedOn: text(c.openedOn),
    closedOn: text(c.closedOn),
    severity: c.severity ?? null,
    failureTypeCode: text(c.failureTypeCode),
    customerSymptoms: text(c.customerSymptoms),
    answers: Object.fromEntries(Object.entries(answers).sort(([a], [b]) => a.localeCompare(b))),
    measureSummary: text(c.measureSummary),
    containmentMeasures: text(c.containmentMeasures),
    rootCause: text(c.rootCause),
    retainedSolutions: text(c.retainedSolutions),
    surveillancePlan: text(c.surveillancePlan),
    whys: (c.whys ?? []).map(w => ({
      branch: w.branch,
      cause: text(w.cause),
      whys: w.whys.map(x => text(x)).filter((x): x is string => x !== null),
      rootCause: !!w.rootCause,
      action: text(w.action)
    })),
    actions: (c.actions ?? []).map(a => ({
      createdOn: text(a.createdOn),
      action: text(a.action),
      responsible: a.responsible ?? null,
      status: a.status,
      plannedOn: text(a.plannedOn),
      doneOn: text(a.doneOn),
      percent: a.percent ?? 0,
      notes: text(a.notes),
      capaId: a.capaId ?? null,
      containment: !!a.containment,
      nature: a.nature ?? null,
      criticity: a.criticity ?? null
    })),
    ishikawaId: text(c.ishikawaId),
    measuresEnabled: !!c.measuresEnabled,
    capabilityStudy: !!c.capabilityStudy,
    gageRrStudy: !!c.gageRrStudy
  };
}

function fileName(response: HttpResponse<Blob>): string | null {
  const header = response.headers.get('Content-Disposition');
  const found = header ? /filename\*?=(?:UTF-8'')?"?([^";]+)"?/i.exec(header) : null;
  return found ? decodeURIComponent(found[1]) : null;
}

function saveAs(blob: Blob, name: string): void {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = name;
  link.click();
  URL.revokeObjectURL(url);
}
