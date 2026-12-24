import { DOCUMENT } from '@angular/common';
import { Component, Inject, OnDestroy, OnInit, Optional, ViewEncapsulation } from '@angular/core';
import { FormControl, FormGroup } from '@angular/forms';
import { MAT_DIALOG_DATA } from '@angular/material/dialog';
import { Subject, Subscription } from 'rxjs';
import { takeUntil } from 'rxjs/operators';

import { safeErrorMessage } from '../../../../core/http/error-message';
import { GenerationWaitExceeded, ProceduresIaService } from '../../procedures-ia.service';
import {
  CategoryOption,
  GenerateProcedureRequest,
  ProcedureMode,
  ProcedureOptions,
  ProcedureView
} from '../../procedures-ia.types';

export interface ProcedureWindowData {
  /** Procédure à rouvrir, ou `null` pour en générer une nouvelle. */
  procedureId: string | null;
}

/** Ce que montre la partie droite de la fenêtre. */
export type WindowState = 'empty' | 'opening' | 'generating' | 'preparing' | 'error' | 'ready';

/** Classe posée sur `<body>` pendant l'aperçu : seule la procédure s'imprime. */
export const PRINT_BODY_CLASS = 'procia-printing';

/**
 * La fenêtre « Nouvelle procédure » : les critères à gauche, le document à
 * droite (maquette de référence).
 *
 * <p>Les listes viennent du serveur et l'écran n'envoie que leurs CODES : c'est
 * le serveur qui les valide, et lui seul construit à partir d'elles les
 * recherches de sources. La fonction du pilote, la catégorie, le type et le
 * détail ne sont jamais saisis librement.
 *
 * <p>Encapsulation levée : l'aperçu imprimable doit atteindre la couche de
 * superposition de Material, hors de l'hôte du composant. Toutes les classes
 * portent le préfixe `procia-`.
 */
@Component({
  selector: 'qos-procedure-window',
  templateUrl: './procedure-window.component.html',
  styleUrls: ['./procedure-window.component.scss'],
  encapsulation: ViewEncapsulation.None,
  standalone: false
})
export class ProcedureWindowComponent implements OnInit, OnDestroy {

  readonly form = new FormGroup({
    organisation: new FormControl('', { nonNullable: true }),
    redacteur: new FormControl<string | null>(null),
    pilotFunction: new FormControl('', { nonNullable: true }),
    category: new FormControl('', { nonNullable: true }),
    subcategory: new FormControl({ value: '', disabled: true }, { nonNullable: true }),
    type: new FormControl('', { nonNullable: true }),
    detail: new FormControl('', { nonNullable: true }),
    sector: new FormControl('', { nonNullable: true }),
    language: new FormControl('fr', { nonNullable: true }),
    context: new FormControl('', { nonNullable: true })
  });

  options: ProcedureOptions | null = null;
  optionsError = '';
  /** Codes des référentiels choisis. */
  readonly referentials = new Set<string>();

  state: WindowState = 'empty';
  error = '';
  /** Mode de la dernière génération demandée : le repli local ne se propose qu'après un échec de l'IA. */
  lastMode: ProcedureMode | null = null;
  busy = false;
  view: ProcedureView | null = null;
  solo = false;

  readonly redacteurLabel = $localize`:@@procia.form.redacteur:Créateur (rédacteur)`;
  readonly closeLabel = $localize`:@@procia.window.close:Fermer`;

  private genSub: Subscription | null = null;
  private readonly destroy$ = new Subject<void>();

  constructor(
    private readonly svc: ProceduresIaService,
    @Optional() @Inject(MAT_DIALOG_DATA) private readonly data: ProcedureWindowData | null,
    @Inject(DOCUMENT) private readonly document: Document
  ) {}

  ngOnInit(): void {
    this.form.controls.category.valueChanges.pipe(takeUntil(this.destroy$))
      .subscribe(code => this.onCategory(code));
    this.svc.options().pipe(takeUntil(this.destroy$)).subscribe({
      next: o => {
        this.options = o;
        this.applyDefaults(o);
        if (this.view) { this.prefill(this.view); }
      },
      error: err => {
        this.optionsError = safeErrorMessage(err,
          $localize`:@@procia.form.options-failed:Les listes de critères n’ont pas pu être chargées.`);
      }
    });
    const id = this.data?.procedureId ?? null;
    if (id) {
      this.state = 'opening';
      this.svc.get(id).pipe(takeUntil(this.destroy$)).subscribe({
        next: v => {
          this.view = v;
          this.state = 'ready';
          if (this.options) { this.prefill(v); }
        },
        error: err => {
          this.error = safeErrorMessage(err, $localize`:@@procia.window.not-found:Procédure introuvable.`);
          this.state = 'error';
        }
      });
    }
  }

  ngOnDestroy(): void {
    this.genSub?.unsubscribe();
    this.document.body.classList.remove(PRINT_BODY_CLASS);
    this.destroy$.next();
    this.destroy$.complete();
  }

  get category(): CategoryOption | null {
    const code = this.form.controls.category.value;
    return this.options?.categories.find(c => c.code === code) ?? null;
  }

  get missingCriteria(): boolean {
    return !this.form.controls.category.value || !this.form.controls.subcategory.value;
  }

  get canGenerate(): boolean {
    return !this.busy && !!this.options && !this.missingCriteria;
  }

  /** Le badge de la barre de titre : le mode du document affiché, l'IA tant qu'il n'y en a pas. */
  get modeLabel(): string {
    return this.view?.mode === 'LOCAL'
      ? $localize`:@@procia.mode.local:Modèle local`
      : $localize`:@@procia.mode.ai:IA`;
  }

  get hint(): string {
    return this.missingCriteria
      ? $localize`:@@procia.form.hint-required:Catégorie et sous-catégorie sont obligatoires.`
      : $localize`:@@procia.form.hint-draft:L’IA propose, vous décidez : le résultat est un brouillon.`;
  }

  get subPlaceholder(): string {
    return this.category
      ? $localize`:@@procia.form.sub-choose:— Choisir une sous-catégorie —`
      : $localize`:@@procia.form.sub-first:— Choisissez d’abord une catégorie —`;
  }

  get loadingText(): string {
    return this.state === 'generating'
      ? $localize`:@@procia.load.ai:L’IA rédige votre procédure…`
      : this.state === 'preparing'
        ? $localize`:@@procia.load.local:Préparation du modèle…`
        : $localize`:@@procia.load.opening:Chargement de la procédure…`;
  }

  isRef(code: string): boolean {
    return this.referentials.has(code);
  }

  toggleRef(code: string): void {
    if (this.referentials.has(code)) {
      this.referentials.delete(code);
    } else {
      this.referentials.add(code);
    }
  }

  generate(mode: ProcedureMode = 'AI'): void {
    if (this.busy || !this.options || this.missingCriteria) { return; }
    const v = this.form.getRawValue();
    const req: GenerateProcedureRequest = {
      organisation: v.organisation.trim(),
      redacteurAccountId: v.redacteur,
      pilotFunction: v.pilotFunction,
      category: v.category,
      subcategory: v.subcategory,
      type: v.type,
      detail: v.detail,
      sector: v.sector,
      language: v.language,
      referentials: this.options.referentials.map(r => r.code).filter(c => this.referentials.has(c)),
      context: v.context.trim(),
      mode
    };
    this.busy = true;
    this.lastMode = mode;
    this.error = '';
    this.state = mode === 'AI' ? 'generating' : 'preparing';
    this.genSub?.unsubscribe();
    // L'IA rédige en arrière-plan : on suit la tâche jusqu'à la procédure. Le modèle local répond tout de suite.
    const call = mode === 'AI' ? this.svc.draftWithAi(req) : this.svc.generate(req);
    this.genSub = call.subscribe({
      next: view => {
        this.view = view;
        this.state = 'ready';
        this.busy = false;
        this.genSub = null;
      },
      error: err => {
        this.error = err instanceof GenerationWaitExceeded
          ? $localize`:@@procia.error.wait-exceeded:La rédaction prend plus de temps que prévu. Si elle aboutit, la procédure apparaîtra dans « Procédures en cours ».`
          : safeErrorMessage(err, $localize`:@@procia.error.unknown:Erreur inconnue.`);
        this.state = 'error';
        this.busy = false;
        this.genSub = null;
      }
    });
  }

  /** « Annuler » : on abandonne la réponse attendue, comme la maquette interrompt sa requête. */
  cancel(): void {
    this.genSub?.unsubscribe();
    this.genSub = null;
    this.busy = false;
    this.error = $localize`:@@procia.error.cancelled:Génération annulée.`;
    this.state = 'error';
  }

  onView(view: ProcedureView): void {
    this.view = view;
  }

  setSolo(on: boolean): void {
    this.solo = on;
    this.document.body.classList.toggle(PRINT_BODY_CLASS, on);
  }

  private onCategory(code: string): void {
    const sub = this.form.controls.subcategory;
    const cat = this.options?.categories.find(c => c.code === code) ?? null;
    sub.setValue('');
    if (cat) {
      sub.enable({ emitEvent: false });
      this.form.controls.type.setValue(cat.type);
    } else {
      sub.disable({ emitEvent: false });
    }
  }

  private applyDefaults(o: ProcedureOptions): void {
    const c = this.form.controls;
    c.pilotFunction.setValue(o.pilotFunctions[0]?.code ?? '');
    c.type.setValue(o.types[0]?.code ?? '');
    c.detail.setValue(o.details.find(d => d.code === 'STANDARD')?.code ?? o.details[0]?.code ?? '');
    c.sector.setValue(o.sectors[0]?.code ?? '');
  }

  /** Une procédure rouverte remet ses critères dans le formulaire. */
  private prefill(v: ProcedureView): void {
    const c = this.form.controls;
    const k = v.criteria;
    c.organisation.setValue(v.organisation ?? '');
    c.redacteur.setValue(k.redacteur?.accountId ?? null);
    c.pilotFunction.setValue(k.pilotFunction?.code ?? c.pilotFunction.value);
    c.category.setValue(k.category?.code ?? '');
    c.subcategory.setValue(k.subcategory?.code ?? '');
    c.type.setValue(k.type?.code ?? c.type.value);
    c.detail.setValue(k.detail?.code ?? c.detail.value);
    c.sector.setValue(k.sector?.code ?? c.sector.value);
    c.language.setValue(k.language ?? 'fr');
    c.context.setValue(k.context ?? '');
    this.referentials.clear();
    (k.referentials ?? []).forEach(r => this.referentials.add(r.code));
  }
}
