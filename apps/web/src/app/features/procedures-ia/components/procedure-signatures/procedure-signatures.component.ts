import {
  Component,
  EventEmitter,
  Inject,
  Input,
  LOCALE_ID,
  OnChanges,
  OnDestroy,
  OnInit,
  Output,
  SimpleChanges
} from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Observable, Subject, of } from 'rxjs';
import { catchError, concatMap, map, takeUntil } from 'rxjs/operators';

import { AuthService } from '../../../../core/auth/auth.service';
import { DirectoryUser } from '../../../../core/directory/directory.types';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { ProceduresIaService } from '../../procedures-ia.service';
import {
  CodeLabel,
  ProcedureSignatory,
  ProcedureView,
  SignatoryInput,
  SignatoryStatus
} from '../../procedures-ia.types';
import { formatDateTime, mailtoHref } from '../procedure-editor/procedure-editor.component';

/** Une ligne du panneau, telle qu'on la modifie avant de l'enregistrer. */
export interface SignatoryRow {
  id: string | null;
  accountId: string | null;
  displayName: string | null;
  email: string | null;
  functionCode: string;
  functionLabel: string;
  pilot: boolean;
  required: boolean;
  status: SignatoryStatus;
  signedAt: string | null;
  hash: string | null;
}

/** Type du refus « second facteur exigé », distinct d'un simple manque de droit. */
export const STEP_UP_TYPE = 'https://qualitos.io/errors/step-up-required';

type Outcome = { ok: true; view: ProcedureView } | { ok: false; error: unknown };

const TOAST_MS = 6000;

/**
 * Le panneau « Signatures » de la maquette.
 *
 * <p>Les signataires sont choisis dans l'annuaire du client (`qos-user-picker`) :
 * on désigne une personne, jamais un nom ou une adresse saisis. Le pilote
 * approuve obligatoirement ; chaque autre ligne est facultative, ou obligatoire
 * si l'on coche la case. Chaque changement est enregistré aussitôt
 * (`PUT …/signatories`, en file), de sorte qu'une procédure rouverte retrouve
 * ses signataires.
 *
 * <p>Seule la personne désignée sur une ligne peut la signer : le bouton
 * « Signer » n'apparaît que sur SA ligne, et le serveur le vérifie de son côté
 * (403). Signer exige le second facteur : faute de lui, le serveur répond
 * « step-up-required » et l'on propose de se réauthentifier, sans déconnecter.
 */
@Component({
  selector: 'qos-procedure-signatures',
  templateUrl: './procedure-signatures.component.html',
  styleUrls: ['./procedure-signatures.component.scss'],
  standalone: false
})
export class ProcedureSignaturesComponent implements OnInit, OnChanges, OnDestroy {

  @Input({ required: true }) view!: ProcedureView;
  /** Fonctions proposées aux signataires autres que le pilote. */
  @Input() functions: CodeLabel[] = [];
  /** Un enregistrement du contenu est en cours : demander ou signer attendrait une empreinte périmée. */
  @Input() locked = false;

  @Output() readonly viewChange = new EventEmitter<ProcedureView>();

  rows: SignatoryRow[] = [];
  /** Ligne dont le cadre de signature est ouvert. */
  signingId: string | null = null;
  typedName = '';
  certified = false;
  busy = false;

  readonly personLabel = $localize`:@@procia.sig.person:Signataire`;

  private pending = 0;
  private readonly save$ = new Subject<void>();
  private readonly destroy$ = new Subject<void>();

  constructor(
    private readonly svc: ProceduresIaService,
    private readonly auth: AuthService,
    private readonly snack: MatSnackBar,
    @Inject(LOCALE_ID) private readonly locale: string
  ) {}

  ngOnInit(): void {
    this.save$.pipe(
      concatMap(() => this.settle(this.svc.updateSignatories(this.view.id, this.inputs()))),
      takeUntil(this.destroy$)
    ).subscribe(outcome => {
      this.pending--;
      if (outcome.ok) {
        this.emit(outcome.view);
      } else {
        this.toast(safeErrorMessage(outcome.error,
          $localize`:@@procia.sig.save-failed:Les signataires n’ont pas pu être enregistrés.`));
        if (this.pending === 0) { this.rows = this.fromView(this.view); }
      }
    });
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['view'] && this.view && this.pending === 0) {
      this.rows = this.fromView(this.view);
    }
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  /* ---------- lecture ---------- */

  get me(): string | null {
    return this.auth.snapshot()?.userId || null;
  }

  /** Les signatures se demandent sur un document validé, chaque signataire désigné. */
  get complete(): boolean {
    return this.rows.every(r => r.status !== 'DRAFT' || !!r.accountId);
  }

  get canRequest(): boolean {
    return this.view.status === 'VALIDE' && this.complete && this.rows.some(r => r.status === 'DRAFT')
      && !this.busy && !this.locked && this.pending === 0;
  }

  get hint(): string {
    if (!['VALIDE', 'SIGNATURE', 'APPROUVE'].includes(this.view.status)) {
      return $localize`:@@procia.sig.hint-validate:Validez d’abord le brouillon pour pouvoir demander les signatures.`;
    }
    if (this.view.status === 'VALIDE' && !this.complete) {
      return $localize`:@@procia.sig.hint-person:Renseignez la personne de chaque signataire.`;
    }
    return '';
  }

  /**
   * Signatures demandées ou procédure approuvée : le serveur refuse alors tout
   * changement de signataires (409) ; seule une demande de modification les rouvre.
   */
  get signatoriesFrozen(): boolean {
    return this.view.status === 'SIGNATURE' || this.view.status === 'APPROUVE';
  }

  editable(r: SignatoryRow): boolean {
    return !this.signatoriesFrozen && r.status === 'DRAFT';
  }

  canSign(r: SignatoryRow): boolean {
    return r.status === 'REQUESTED' && !!r.id && !!r.accountId && r.accountId === this.me;
  }

  pilotFunctionText(r: SignatoryRow): string {
    const label = r.functionLabel;
    return $localize`:@@procia.sig.pilot-function:Pilote · ${label}:function:`;
  }

  statusText(r: SignatoryRow): string {
    return r.status === 'SIGNED' ? $localize`:@@procia.sig.signed:Signé`
      : r.status === 'REQUESTED' ? $localize`:@@procia.sig.requested:Signature demandée`
        : $localize`:@@procia.sig.not-requested:Non demandée`;
  }

  statusClass(r: SignatoryRow): string {
    return r.status === 'SIGNED' ? 'v' : r.status === 'REQUESTED' ? 'b' : 'g';
  }

  signedText(r: SignatoryRow): string {
    const when = formatDateTime(r.signedAt, this.locale);
    const hash = (r.hash ?? '').slice(0, 12);
    return $localize`:@@procia.sig.signed-at:le ${when}:date: · empreinte ${hash}:hash:`;
  }

  certifyText(): string {
    const v = this.view.version;
    const hash = (this.view.contentHash ?? '').slice(0, 12);
    return $localize`:@@procia.sig.certify:Je certifie avoir lu ce document et j’approuve son contenu (V${v}:version:, empreinte ${hash}:hash:).`;
  }

  mailHref(r: SignatoryRow): string {
    const titre = this.view.titre;
    const name = r.displayName ?? '';
    const code = this.view.code;
    const v = this.view.version;
    const hash = (this.view.contentHash ?? '').slice(0, 12);
    const fn = r.functionLabel;
    const author = this.view.criteria.redacteur?.displayName ?? '';
    return mailtoHref(r.email ?? '',
      $localize`:@@procia.mail.sign-subject:Signature demandée : ${titre}:title:`,
      $localize`:@@procia.mail.sign-body:Bonjour ${name}:name:,\n\nMerci de relire et signer la procédure « ${titre}:title: » (${code}:code:, V${v}:version:, empreinte ${hash}:hash:) en tant que ${fn}:function:.\n\nCordialement,\n${author}:author:`);
  }

  trackRow(i: number, r: SignatoryRow): string {
    return r.id ?? 'new-' + i;
  }

  /* ---------- modifications ---------- */

  onPerson(r: SignatoryRow, user: DirectoryUser | null): void {
    if ((user?.accountId ?? null) === r.accountId) { return; }
    r.accountId = user?.accountId ?? null;
    r.displayName = user?.displayName ?? null;
    r.email = user?.email ?? null;
    this.persist();
  }

  onFunction(r: SignatoryRow, code: string): void {
    r.functionCode = code;
    r.functionLabel = this.functions.find(f => f.code === code)?.label ?? code;
    this.persist();
  }

  onRequired(r: SignatoryRow, required: boolean): void {
    r.required = required;
    this.persist();
  }

  add(): void {
    if (this.signatoriesFrozen) { return; }
    const fn = this.functions[1] ?? this.functions[0];
    this.rows.push({
      id: null, accountId: null, displayName: null, email: null,
      functionCode: fn?.code ?? '', functionLabel: fn?.label ?? '',
      pilot: false, required: false, status: 'DRAFT', signedAt: null, hash: null
    });
    this.persist();
  }

  remove(r: SignatoryRow): void {
    if (r.pilot || this.signatoriesFrozen) { return; }
    this.rows = this.rows.filter(x => x !== r);
    this.persist();
  }

  request(): void {
    if (!this.canRequest) { return; }
    this.busy = true;
    this.svc.requestSignatures(this.view.id).pipe(takeUntil(this.destroy$)).subscribe({
      next: v => {
        this.busy = false;
        this.emit(v);
        this.toast($localize`:@@procia.sig.requested-toast:Demandes créées : envoyez-les par e-mail.`);
      },
      error: err => { this.busy = false; this.toast(this.errMsg(err)); }
    });
  }

  /* ---------- signature ---------- */

  toggleSign(r: SignatoryRow): void {
    if (this.signingId === r.id) {
      this.signingId = null;
      return;
    }
    this.signingId = r.id;
    this.typedName = '';
    this.certified = false;
  }

  sign(r: SignatoryRow): void {
    if (!r.id || this.busy || this.locked) { return; }
    const typed = this.typedName.trim();
    if (typed.toLowerCase() !== (r.displayName ?? '').trim().toLowerCase() || !this.certified) {
      this.toast($localize`:@@procia.sig.typed-mismatch:Saisissez exactement le nom indiqué et cochez la case.`);
      return;
    }
    const before = this.view.status;
    this.busy = true;
    this.svc.sign(this.view.id, r.id, { typedName: typed, certified: true, contentHash: this.view.contentHash })
      .pipe(takeUntil(this.destroy$)).subscribe({
        next: v => {
          this.busy = false;
          this.signingId = null;
          this.emit(v);
          if (v.status === 'APPROUVE' && before !== 'APPROUVE') {
            const version = v.version;
            this.toast($localize`:@@procia.sig.approved:Procédure approuvée, version ${version}:version:.`);
          }
        },
        error: err => {
          this.busy = false;
          if (isStepUpRequired(err)) {
            this.askSecondFactor();
            return;
          }
          this.toast(this.errMsg(err));
          if ((err as { status?: number })?.status === 409) { this.reload(); }
        }
      });
  }

  /* ---------- interne ---------- */

  private askSecondFactor(): void {
    const ref = this.snack.open(
      $localize`:@@procia.sig.step-up:La signature exige votre code à usage unique.`,
      $localize`:@@stepup.reauthenticate:Se réauthentifier`,
      { duration: 10000 });
    ref.onAction().pipe(takeUntil(this.destroy$)).subscribe(() => {
      if (!this.auth.stepUp(`/procedures-ia?open=${encodeURIComponent(this.view.id)}`)) {
        this.snack.open(
          $localize`:@@stepup.unavailable:Second facteur indisponible sur cet environnement.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
      }
    });
  }

  private persist(): void {
    this.pending++;
    this.save$.next();
  }

  private inputs(): SignatoryInput[] {
    const ordered = [...this.rows.filter(r => r.pilot), ...this.rows.filter(r => !r.pilot)];
    return ordered.map(r => ({ id: r.id, accountId: r.accountId, functionCode: r.functionCode, required: r.pilot || r.required }));
  }

  private fromView(v: ProcedureView): SignatoryRow[] {
    const all = [...v.signatories.filter(s => s.pilot), ...v.signatories.filter(s => !s.pilot)];
    return all.map((s: ProcedureSignatory) => ({
      id: s.id, accountId: s.accountId, displayName: s.displayName, email: s.email,
      functionCode: s.function.code, functionLabel: s.function.label,
      pilot: s.pilot, required: s.required, status: s.status, signedAt: s.signedAt, hash: s.hash
    }));
  }

  private emit(v: ProcedureView): void {
    this.viewChange.emit(v);
  }

  private reload(): void {
    this.svc.get(this.view.id).pipe(takeUntil(this.destroy$)).subscribe({
      next: v => this.emit(v),
      error: () => undefined
    });
  }

  private settle(obs: Observable<ProcedureView>): Observable<Outcome> {
    return obs.pipe(
      map((view): Outcome => ({ ok: true, view })),
      catchError(error => of<Outcome>({ ok: false, error }))
    );
  }

  private errMsg(err: unknown): string {
    return safeErrorMessage(err, $localize`:@@procia.error.unknown:Erreur inconnue.`);
  }

  private toast(message: string): void {
    this.snack.open(message, undefined, { duration: TOAST_MS });
  }
}

/** Le refus se reconnaît à son TYPE : un manque de droit répond lui aussi 403. */
export function isStepUpRequired(err: unknown): boolean {
  const e = err as { status?: number; error?: { type?: string } };
  return e?.status === 403 && e?.error?.type === STEP_UP_TYPE;
}
