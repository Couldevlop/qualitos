import {
  Component,
  ElementRef,
  EventEmitter,
  Inject,
  Input,
  LOCALE_ID,
  OnChanges,
  OnDestroy,
  OnInit,
  Output,
  SimpleChanges,
  ViewChild
} from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { SafeHtml } from '@angular/platform-browser';
import { Observable, Subject, of } from 'rxjs';
import { catchError, concatMap, map, takeUntil } from 'rxjs/operators';

import { safeErrorMessage } from '../../../../core/http/error-message';
import { filenameFromResponse, saveBlobAs } from '../../../../core/http/file-download';
import { QOS_DIALOG_DEFAULTS } from '../../../../core/ui/dialog-defaults';
import { ProcedureDiagramService } from '../../procedure-diagram.service';
import {
  TableView,
  blocksToHtml,
  buildBlocks,
  critClass,
  diagramKindOf,
  revisionColumns,
  revisionRows,
  sigRows,
  signatureColumns,
  statusBadgeClass,
  statusLabel,
  stepColumns,
  storedColumn,
  svgToPng,
  toText,
  viewOf
} from '../../procedure-document';
import { loopTarget } from '../../procedure-svg';
import { ProceduresIaService } from '../../procedures-ia.service';
import {
  CodeLabel,
  ExportFormat,
  ProcedureContentUpdate,
  ProcedureOptions,
  ProcedureSection,
  ProcedureStep,
  ProcedureView
} from '../../procedures-ia.types';
import {
  ProcedurePublishDialogComponent,
  ProcedurePublishDialogData
} from '../procedure-publish-dialog/procedure-publish-dialog.component';

/** Une section prête à l'affichage : son numéro, son tableau lu, son schéma. */
export interface RenderedSection {
  s: ProcedureSection;
  n: number;
  /** Le tableau tel qu'on le lit (criticité calculée), vide hors tableau. */
  table: TableView;
  diagram: SafeHtml | null;
  aiEditable: boolean;
  deletable: boolean;
}

/** Champs éditables d'une étape (le N° ne l'est pas). */
export type StepField = 'activite' | 'responsable' | 'entree' | 'sortie' | 'enregistrement' | 'description';

export type HeaderField = 'titre' | 'organisation' | 'code' | 'dateApplication';

/** Valeur du choix « Autre section (je la décris) ». */
export const OTHER_SECTION = '__';

interface AiEditState {
  sectionId: string;
  text: string;
  busy: boolean;
  failed: boolean;
}

type Outcome = { ok: true; view: ProcedureView } | { ok: false; error: unknown };

/** Durée d'affichage d'une notification, celle de la maquette. */
const TOAST_MS = 6000;

/**
 * Le document généré, tel que la maquette le montre : barre d'actions, cartouche,
 * sections numérotées modifiables, notes et sources de l'IA, signatures, journal.
 *
 * <p>MODIFICATIONS EN LIGNE. Chaque texte se modifie en cliquant dessus ; à la
 * sortie du champ, la procédure ENTIÈRE est renvoyée (`PUT …/content`). Les
 * envois sont mis en file (`concatMap`) et le contenu n'est repris du serveur
 * qu'une fois la file vide : sans cela, une réponse arrivée pendant qu'on écrit
 * dans le champ suivant effacerait la saisie, et un second envoi construit sur
 * l'ancienne version perdrait la première modification.
 *
 * <p>Ce qu'une modification invalide (validation, signatures, passage en 1.1
 * après approbation) est décidé par le serveur : l'écran relit le statut, il ne
 * le recalcule pas.
 */
@Component({
  selector: 'qos-procedure-editor',
  templateUrl: './procedure-editor.component.html',
  styleUrls: ['./procedure-editor.component.scss'],
  standalone: false
})
export class ProcedureEditorComponent implements OnInit, OnChanges, OnDestroy {

  @Input({ required: true }) view!: ProcedureView;
  @Input() options: ProcedureOptions | null = null;
  @Input() solo = false;

  @Output() readonly viewChange = new EventEmitter<ProcedureView>();
  @Output() readonly soloChange = new EventEmitter<boolean>();

  @ViewChild('sigAnchor') private sigAnchor?: ElementRef<HTMLElement>;
  @ViewChild('panelBox') private panelBox?: ElementRef<HTMLTextAreaElement>;

  /** La copie de travail : les saisies s'y appliquent avant de partir au serveur. */
  doc!: ProcedureView;
  rendered: RenderedSection[] = [];

  panel: 'modif' | 'add' | 'fallback' | null = null;
  modifText = '';
  addChoice = '';
  addDescription = '';
  addBusy = false;
  addFailed = false;
  fallbackKind: ExportFormat = 'pdf';
  fallbackWhy = '';
  aiEdit: AiEditState | null = null;
  /** Geste en cours (validation, demande de modification) : un second clic attend. */
  busy = false;

  readonly otherSection = OTHER_SECTION;
  readonly stepCols = stepColumns();
  readonly triggerLabel = $localize`:@@procia.doc.trigger:Déclencheur : `;
  readonly aiUnavailableTitle =
    $localize`:@@procia.doc.ai-unavailable:IA indisponible dans cette vue : modifiez directement le texte`;

  private pending = 0;
  private lastEmitted: ProcedureView | null = null;
  private readonly contentSave$ = new Subject<string>();
  private readonly destroy$ = new Subject<void>();

  constructor(
    private readonly svc: ProceduresIaService,
    private readonly diagrams: ProcedureDiagramService,
    private readonly snack: MatSnackBar,
    private readonly dialog: MatDialog,
    @Inject(LOCALE_ID) private readonly locale: string
  ) {}

  ngOnInit(): void {
    this.contentSave$.pipe(
      concatMap(motif => this.settle(this.svc.updateContent(this.doc.id, this.contentBody(motif)))),
      takeUntil(this.destroy$)
    ).subscribe(outcome => {
      this.pending--;
      if (outcome.ok) {
        this.fromServer(outcome.view);
      } else {
        this.toast(safeErrorMessage(outcome.error,
          $localize`:@@procia.edit.save-failed:La modification n’a pas pu être enregistrée.`));
        if (this.pending === 0) { this.reload(); }
      }
    });
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['view'] && this.view && this.view !== this.lastEmitted) {
      this.adopt(this.view);
    }
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  /* ---------- lecture ---------- */

  get saving(): boolean {
    return this.pending > 0;
  }

  get statusText(): string {
    return statusLabel(this.doc.status);
  }

  get badgeClass(): string {
    return statusBadgeClass(this.doc.status);
  }

  get metaLine(): string {
    const v = this.doc.version;
    const st = this.statusText;
    const h = (this.doc.contentHash ?? '').slice(0, 16);
    return $localize`:@@procia.doc.meta:Version ${v}:version: · ${st}:status: · empreinte SHA-256 ${h}:hash: · les textes du document sont modifiables en cliquant dessus`;
  }

  get journalTitle(): string {
    const n = this.doc.journal?.length ?? 0;
    return $localize`:@@procia.journal.title:Journal d’audit (${n}:count:)`;
  }

  get gedLinkText(): string {
    const code = this.doc.gedDocumentCode ?? '';
    return $localize`:@@procia.publish.link:Document GED : ${code}:code:`;
  }

  get additionalSections(): CodeLabel[] {
    return this.options?.additionalSections ?? [];
  }

  get addButtonText(): string {
    if (this.doc.mode !== 'AI') {
      return $localize`:@@procia.add.empty:Ajouter une section vide`;
    }
    if (this.addBusy) { return $localize`:@@procia.add.busy:L’IA rédige…`; }
    return this.addFailed ? $localize`:@@procia.common.retry:Réessayer`
      : $localize`:@@procia.add.ai:Générer la section avec l’IA`;
  }

  get aiApplyText(): string {
    if (this.aiEdit?.busy) { return $localize`:@@procia.ai-edit.busy:L’IA modifie…`; }
    return this.aiEdit?.failed ? $localize`:@@procia.common.retry:Réessayer`
      : $localize`:@@procia.ai-edit.apply:Appliquer avec l’IA`;
  }

  get fallbackTitle(): string {
    const kind = this.fallbackKind === 'docx' ? 'Word' : 'PDF';
    const why = this.fallbackWhy;
    return $localize`:@@procia.export.fallback-title:L’export ${kind}:kind: direct n’a pas abouti : ${why}:why:.`;
  }

  isWebLink(reference: string | null | undefined): boolean {
    return /^https?:\/\/[^\s]+$/i.test(reference ?? '');
  }

  sourceKindLabel(kind: string): string {
    return kind === 'GED' ? $localize`:@@procia.sources.ged:GED`
      : kind === 'NORME' ? $localize`:@@procia.sources.norm:Norme`
        : $localize`:@@procia.sources.web:Web`;
  }

  critClass(value: string): string {
    return critClass(value);
  }

  decisionText(s: ProcedureSection, k: number): string {
    const steps = s.steps ?? [];
    const t = loopTarget(steps[k]?.non, k + 1, steps.length);
    return $localize`:@@procia.doc.decision:Décision : en cas de réponse négative, retour à l’étape ${t}:step:.`;
  }

  fmt(iso: string | null | undefined): string {
    return formatDateTime(iso, this.locale);
  }

  trackSection(_: number, r: RenderedSection): string {
    return r.s.id;
  }

  trackIndex(i: number): number {
    return i;
  }

  /* ---------- modifications en ligne ---------- */

  editHeader(field: HeaderField, value: string): void {
    this.doc[field] = value;
    this.changed();
  }

  editPara(s: ProcedureSection, k: number, value: string): void {
    (s.paras ??= [])[k] = value;
    this.changed();
  }

  editItem(s: ProcedureSection, k: number, value: string): void {
    (s.items ??= [])[k] = value;
    this.changed();
  }

  /** Une cellule de tableau : `shown` est le rang affiché, criticité comprise. */
  editCell(r: RenderedSection, row: number, shown: number, value: string): void {
    const rows = (r.s.rows ??= []);
    (rows[row] ??= [])[storedColumn(shown, r.table.ci)] = value;
    this.changed();
  }

  editStep(s: ProcedureSection, k: number, field: StepField, value: string): void {
    const step = (s.steps ?? [])[k] as ProcedureStep | undefined;
    if (!step) { return; }
    step[field] = value;
    this.changed();
  }

  editTrigger(s: ProcedureSection, value: string): void {
    s.declencheur = value;
    this.changed();
  }

  deleteSection(s: ProcedureSection): void {
    const idx = this.doc.sections.indexOf(s);
    if (idx < 0) { return; }
    this.doc.sections.splice(idx, 1);
    this.changed($localize`:@@procia.motif.deleted:section supprimée : ${s.titre}:title:`);
    this.snack.open($localize`:@@procia.toast.deleted:Section « ${s.titre}:title: » supprimée.`,
      $localize`:@@procia.common.undo:Annuler`, { duration: TOAST_MS })
      .onAction().pipe(takeUntil(this.destroy$)).subscribe(() => {
        this.doc.sections.splice(Math.min(idx, this.doc.sections.length), 0, s);
        this.changed($localize`:@@procia.motif.restored:suppression annulée : ${s.titre}:title:`);
      });
  }

  /* ---------- modification par l'IA ---------- */

  toggleAiEdit(s: ProcedureSection): void {
    this.aiEdit = this.aiEdit?.sectionId === s.id ? null : { sectionId: s.id, text: '', busy: false, failed: false };
  }

  applyAiEdit(): void {
    const st = this.aiEdit;
    if (!st || st.busy || this.saving) { return; }
    const instruction = st.text.trim();
    if (!instruction) { return; }
    st.busy = true;
    this.svc.aiEditSection(this.doc.id, st.sectionId, instruction).pipe(takeUntil(this.destroy$)).subscribe({
      next: v => {
        this.aiEdit = null;
        this.fromServer(v);
        this.toast($localize`:@@procia.toast.section-edited:Section modifiée.`);
      },
      error: err => {
        st.busy = false;
        st.failed = true;
        this.toast(this.errMsg(err));
      }
    });
  }

  /* ---------- barre d'actions ---------- */

  openPanel(kind: 'modif' | 'add'): void {
    this.panel = kind;
    if (kind === 'modif') { this.modifText = ''; }
    if (kind === 'add') {
      this.addChoice = this.additionalSections[0]?.code ?? OTHER_SECTION;
      this.addDescription = '';
      this.addBusy = false;
      this.addFailed = false;
    }
    setTimeout(() => this.panelBox?.nativeElement.focus());
  }

  closePanel(): void {
    this.panel = null;
  }

  validate(): void {
    if (this.busy || this.saving) { return; }
    this.busy = true;
    this.svc.validate(this.doc.id).pipe(takeUntil(this.destroy$)).subscribe({
      next: v => {
        this.busy = false;
        this.fromServer(v);
        this.toast($localize`:@@procia.toast.validated:Brouillon validé. Vous pouvez demander les signatures.`);
      },
      error: err => { this.busy = false; this.toast(this.errMsg(err)); }
    });
  }

  goToSignatures(): void {
    this.sigAnchor?.nativeElement.scrollIntoView({ behavior: 'smooth' });
  }

  submitModification(): void {
    const message = this.modifText.trim();
    if (!message) { this.panelBox?.nativeElement.focus(); return; }
    if (this.busy) { return; }
    this.busy = true;
    this.svc.requestModification(this.doc.id, message).pipe(takeUntil(this.destroy$)).subscribe({
      next: v => {
        this.busy = false;
        this.fromServer(v);
        const r = v.criteria.redacteur;
        const titre = v.titre;
        const version = v.version;
        const name = r?.displayName ?? '';
        openMailto(r?.email ?? '',
          $localize`:@@procia.mail.modif-subject:Demande de modification : ${titre}:title:`,
          $localize`:@@procia.mail.modif-body:Bonjour ${name}:name:,\n\nUne modification est demandée sur « ${titre}:title: » (V${version}:version:) :\n\n${message}:message:`);
        this.panel = null;
        this.toast($localize`:@@procia.toast.modif:Demande enregistrée, statut « Modification demandée ».`);
      },
      error: err => { this.busy = false; this.toast(this.errMsg(err)); }
    });
  }

  submitAddSection(): void {
    if (this.addBusy || this.saving) { return; }
    const other = this.addChoice === OTHER_SECTION;
    const option = this.additionalSections.find(o => o.code === this.addChoice);
    const description = this.addDescription.trim();
    const name = other ? (description || $localize`:@@procia.add.default-name:Nouvelle section`) : (option?.label ?? '');
    const useAi = this.doc.mode === 'AI';
    this.addBusy = useAi;
    this.svc.addSection(this.doc.id, {
      optionCode: other ? null : this.addChoice,
      name,
      description: other ? (description || null) : null,
      useAi
    }).pipe(takeUntil(this.destroy$)).subscribe({
      next: v => {
        this.addBusy = false;
        this.panel = null;
        this.fromServer(v);
        if (useAi) { this.toast($localize`:@@procia.toast.section-added:Section « ${name}:name: » ajoutée avant l’historique.`); }
      },
      error: err => {
        this.addBusy = false;
        this.addFailed = true;
        this.toast(this.errMsg(err));
      }
    });
  }

  exportAs(kind: ExportFormat): void {
    this.toast($localize`:@@procia.toast.export-start:Préparation de l’export ${kind.toUpperCase()}:kind:…`);
    this.svc.export(this.doc.id, kind).pipe(takeUntil(this.destroy$)).subscribe({
      next: resp => {
        if (!resp.body) { this.showFallback(kind, $localize`:@@procia.error.unknown:Erreur inconnue.`); return; }
        const name = filenameFromResponse(resp) ?? exportFilename(this.doc, kind);
        saveBlobAs(resp.body, name);
        this.toast($localize`:@@procia.toast.export-ready:Export prêt : ${name}:name:`);
      },
      error: err => this.showFallback(kind, safeErrorMessage(err, $localize`:@@procia.error.unknown:Erreur inconnue.`))
    });
  }

  async copyText(): Promise<void> {
    try {
      await navigator.clipboard.writeText(toText(this.doc));
      this.toast($localize`:@@procia.toast.text-copied:Texte du document copié.`);
    } catch {
      this.toast($localize`:@@procia.toast.copy-failed:Copie impossible dans cette vue.`);
    }
  }

  /** « Copier pour Word » : le document mis en forme, tableaux et schémas (PNG) compris. */
  async copyForWord(): Promise<void> {
    try {
      this.toast($localize`:@@procia.toast.preparing:Préparation du document…`);
      const blocks = await buildBlocks(this.doc, svgToPng, d => this.fmt(d), d => formatDay(d, this.locale));
      const html = blocksToHtml(blocks);
      const text = toText(this.doc);
      if (typeof ClipboardItem === 'undefined' || !navigator.clipboard?.write) {
        throw new Error($localize`:@@procia.copy.no-rich:presse-papiers riche indisponible`);
      }
      await navigator.clipboard.write([new ClipboardItem({
        'text/html': new Blob([html], { type: 'text/html' }),
        'text/plain': new Blob([text], { type: 'text/plain' })
      })]);
      this.toast($localize`:@@procia.toast.word-copied:Document copié : collez-le dans Word (Ctrl+V), tableaux et schémas inclus.`);
    } catch (e) {
      const why = e instanceof Error ? e.message : '';
      this.toast($localize`:@@procia.toast.word-failed:Copie impossible (${why}:why:). L’aperçu s’ouvre : sélectionnez tout (Ctrl+A) puis copiez.`);
      this.soloChange.emit(true);
    }
  }

  preview(): void {
    this.panel = null;
    this.soloChange.emit(true);
  }

  openPublish(): void {
    const data: ProcedurePublishDialogData = { procedureId: this.doc.id };
    this.dialog.open(ProcedurePublishDialogComponent, { ...QOS_DIALOG_DEFAULTS, data })
      .afterClosed().pipe(takeUntil(this.destroy$)).subscribe((v: ProcedureView | undefined) => {
        if (v) {
          this.fromServer(v);
          const code = v.gedDocumentCode ?? '';
          this.toast($localize`:@@procia.toast.published:Document créé dans la GED : ${code}:code:.`);
        }
      });
  }

  /** Réponse d'un geste qui rend la procédure (signatures, publication…). */
  onServerView(v: ProcedureView): void {
    this.fromServer(v);
  }

  /* ---------- interne ---------- */

  private changed(motif = $localize`:@@procia.motif.text:texte modifié`): void {
    this.refresh();
    this.pending++;
    this.contentSave$.next(motif);
  }

  private contentBody(motif: string): ProcedureContentUpdate {
    return {
      titre: this.doc.titre,
      organisation: this.doc.organisation,
      code: this.doc.code,
      dateApplication: this.doc.dateApplication,
      sections: clone(this.doc.sections),
      motif,
      lockVersion: this.doc.lockVersion
    };
  }

  /** Reprend la réponse du serveur, sans écraser une saisie encore en file. */
  private fromServer(v: ProcedureView): void {
    const local = this.pending > 0 ? {
      titre: this.doc.titre, organisation: this.doc.organisation, code: this.doc.code,
      dateApplication: this.doc.dateApplication, sections: this.doc.sections
    } : null;
    this.doc = clone(v);
    if (local) { Object.assign(this.doc, local); }
    this.refresh();
    this.lastEmitted = v;
    this.viewChange.emit(v);
  }

  private adopt(v: ProcedureView): void {
    this.doc = clone(v);
    this.refresh();
  }

  private reload(): void {
    this.svc.get(this.doc.id).pipe(takeUntil(this.destroy$)).subscribe({
      next: v => this.fromServer(v),
      error: () => undefined
    });
  }

  private refresh(): void {
    const empty: TableView = { cols: [], rows: [], ci: -1 };
    this.rendered = this.doc.sections.map((s, i) => {
      let table = empty;
      if (s.type === 'table') { table = viewOf(s); }
      if (s.type === 'hist') {
        table = { cols: revisionColumns(), rows: revisionRows(this.doc, d => formatDay(d, this.locale)), ci: -1 };
      }
      if (s.type === 'sig') { table = { cols: signatureColumns(), rows: sigRows(this.doc, d => this.fmt(d)), ci: -1 }; }
      const kind = diagramKindOf(s);
      return {
        s,
        n: i + 1,
        table,
        diagram: kind ? this.diagrams.safe(kind, this.doc) : null,
        aiEditable: !['hist', 'sig', 'org'].includes(s.type),
        deletable: !['hist', 'sig'].includes(s.type)
      };
    });
  }

  private settle(obs: Observable<ProcedureView>): Observable<Outcome> {
    return obs.pipe(
      map((view): Outcome => ({ ok: true, view })),
      catchError(error => of<Outcome>({ ok: false, error }))
    );
  }

  private showFallback(kind: ExportFormat, why: string): void {
    this.fallbackKind = kind;
    // La phrase de repli ajoute son propre point final.
    this.fallbackWhy = why.replace(/\.$/, '');
    this.panel = 'fallback';
    this.toast($localize`:@@procia.toast.export-failed:Export direct impossible : voir les solutions proposées.`);
  }

  private errMsg(err: unknown): string {
    return safeErrorMessage(err, $localize`:@@procia.error.unknown:Erreur inconnue.`);
  }

  private toast(message: string): void {
    this.snack.open(message, undefined, { duration: TOAST_MS });
  }
}

function clone<T>(x: T): T {
  return JSON.parse(JSON.stringify(x)) as T;
}

/** Date et heure courtes ; le texte reçu tel quel s'il n'est pas une date. */
export function formatDateTime(iso: string | null | undefined, locale: string): string {
  if (!iso) { return '—'; }
  const d = new Date(iso);
  return isNaN(d.getTime()) ? iso : d.toLocaleString(locale, { dateStyle: 'short', timeStyle: 'short' });
}

/** Date courte ; le texte reçu tel quel s'il n'est pas une date. */
export function formatDay(iso: string | null | undefined, locale: string): string {
  if (!iso) { return '—'; }
  const d = new Date(iso);
  return isNaN(d.getTime()) ? iso : d.toLocaleDateString(locale);
}

/** Le nom du fichier exporté quand le serveur n'en annonce pas (règle de la maquette). */
export function exportFilename(v: ProcedureView, kind: ExportFormat): string {
  const code = v.code.toLowerCase().replace(/[^a-z0-9]+/g, '-');
  const title = v.titre.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '').slice(0, 45);
  return code + '-' + title + '-v' + v.version + (v.status === 'APPROUVE' ? '' : '-brouillon') + '.' + kind;
}

const EMAIL = /^[^\s@?&#]+@[^\s@?&#]+\.[^\s@?&#]+$/;

/** L'adresse d'un `mailto:`, vide si elle n'a pas la forme d'une adresse. */
export function mailtoHref(to: string, subject: string, body: string): string {
  const addr = EMAIL.test(to) ? to : '';
  return 'mailto:' + addr + '?subject=' + encodeURIComponent(subject) + '&body=' + encodeURIComponent(body);
}

/** Ouvre la messagerie de l'utilisateur, comme la maquette (lien cliqué). */
export function openMailto(to: string, subject: string, body: string): void {
  const a = document.createElement('a');
  a.href = mailtoHref(to, subject, body);
  a.target = '_blank';
  a.rel = 'noopener';
  a.click();
}
