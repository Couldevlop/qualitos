import { ComponentFixture, TestBed, discardPeriodicTasks, fakeAsync, tick } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { MatDialog, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, Router, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';

import { AuthService } from '../../../../core/auth/auth.service';
import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { DocumentsService } from '../../../documents/documents.service';
import { DocumentResponse } from '../../../documents/documents.types';
import { StandardsExtrasService } from '../../../standards-extras/standards-extras.service';
import { StandardsSuggestionsSharedModule } from '../../../standards-suggestions/standards-suggestions-shared.module';
import { SharedStandardsComponent } from '../../components/shared-standards/shared-standards.component';
import { RequirementProposalsComponent } from '../../components/requirement-proposals/requirement-proposals.component';
import { StandardsSuggestionsService } from '../../../standards-suggestions/standards-suggestions.service';
import { AnalysisView, EvidenceSuggestion, RequirementProposal, SharedClause } from '../../../standards-suggestions/standards-suggestions.types';
import { MockAuditReport } from '../../../standards-extras/standards-extras.types';
import { StandardsService } from '../../standards.service';
import {
  AdoptionResponse, AlignmentReport, EvidenceResponse, AuditBlancReport, ClauseDetail, RequirementDetail,
  RoadmapSummary, SectionDetail, StandardDetail, UploadedEvidence
} from '../../standards.types';
import { StandardsDetailComponent } from './standards-detail.component';

/**
 * Fiche d'une adoption (§8) — vue de lecture pendant un audit, et, pour les
 * seuls référentiels du tenant, écran de saisie de leur arborescence.
 *
 * L'invariant que cette spec tient : les commandes d'édition n'existent QUE sur
 * un référentiel appartenant au tenant. Les proposer sur une norme livrée
 * promettrait un geste que le serveur refuse (403) — l'utilisateur en
 * conclurait que l'application est cassée, non que la norme est en lecture seule.
 */
describe('StandardsDetailComponent', () => {
  let fixture: ComponentFixture<StandardsDetailComponent>;
  let component: StandardsDetailComponent;
  let svc: jasmine.SpyObj<StandardsService>;
  let dialog: jasmine.SpyObj<MatDialog>;
  let snack: jasmine.SpyObj<MatSnackBar>;
  let extras: jasmine.SpyObj<StandardsExtrasService>;
  let documents: jasmine.SpyObj<DocumentsService>;
  let suggestions: jasmine.SpyObj<StandardsSuggestionsService>;
  /** Le vrai Router (les `routerLink` du gabarit en ont besoin), sa navigation espionnée. */
  let navigate: jasmine.Spy;
  /** Les rôles du porteur du jeton, réglables avant `ngOnInit`. */
  let roles: string[] | undefined;
  let el: HTMLElement;

  const ADOPTION = { id: 'ad1', standardId: 's1', standardCode: 'PRO-002' } as AdoptionResponse;

  /** Une exécution d'audit blanc IA, réduite à ce que la fiche en lit. */
  function run(over: Partial<MockAuditReport> = {}): MockAuditReport {
    return {
      id: 'r9', adoptionId: 'ad1', standardId: 's1', standardCode: 'ISO-9001',
      standardName: 'ISO 9001:2015', readiness: 72.4, majorCount: 3, minorCount: 5,
      observationCount: 1, questionCount: 42, questions: [], gaps: [], remediationPlan: [],
      aiProvider: 'mistral', createdByUserId: 'u1', createdAt: '2026-11-10T09:30:00Z', ...over
    } as MockAuditReport;
  }

  const PROPOSAL: RequirementProposal = {
    outcome: 'PROPOSED', documentTitle: 'PV', citedIds: [],
    requirements: [{ id: 'r1', code: '1.1.1', clauseTitle: 'Fréquence', text: 'Le programme est revu' }]
  };

  const un = (sel: string) => el.querySelector<HTMLElement>(`[data-test="${sel}"]`);

  /**
   * Ouvre l'onglet « Audit blanc » (5e du groupe).
   *
   * <p>Material ne pose le contenu d'un onglet dans le DOM que lorsqu'il
   * devient actif : interroger cet onglet sans l'ouvrir ne trouve rien.
   */
  function ouvrirAuditBlanc(): void {
    fixture.detectChanges();
    component.selectedTab = 4;
    fixture.detectChanges();
  }

  const REQUIREMENT = {
    id: 'r1', code: '1.1.1', text: 'Le programme est revu chaque année',
    obligation: 'MUST', orderIndex: 0
  } as RequirementDetail;

  const CLAUSE = {
    id: 'c1', code: '1.1', title: 'Fréquence', orderIndex: 0, requirements: [REQUIREMENT]
  } as ClauseDetail;

  const SECTION = {
    id: 'sec1', code: '1', title: 'Programmation', orderIndex: 0, clauses: [CLAUSE]
  } as SectionDetail;

  function detail(over: Partial<StandardDetail> = {}): StandardDetail {
    return {
      id: 's1', code: 'PRO-002', fullName: 'Procédure d\'audit interne',
      currentVersion: 'v3', certificationBodyRequired: false, status: 'PUBLISHED',
      sections: [SECTION], owned: true, imported: false, aiTextAllowed: true, ...over
    } as StandardDetail;
  }

  beforeEach(async () => {
    svc = jasmine.createSpyObj<StandardsService>('StandardsService', [
      'getAdoption', 'getStandardDetail', 'listDocumentTemplates', 'listProcessTemplates',
      'listRevisions', 'getAlignment', 'getRoadmap', 'getAuditBlanc', 'listEvidence',
      'addSection', 'updateSection', 'deleteSection',
      'addClause', 'updateClause', 'deleteClause',
      'addRequirement', 'updateRequirement', 'deleteRequirement', 'linkEvidence', 'uploadEvidence'
    ]);
    svc.getAdoption.and.returnValue(of(ADOPTION));
    svc.getStandardDetail.and.returnValue(of(detail()));
    svc.listDocumentTemplates.and.returnValue(of([]));
    svc.listProcessTemplates.and.returnValue(of([]));
    svc.listRevisions.and.returnValue(of([]));
    svc.getAlignment.and.returnValue(throwError(() => ({ status: 504 })));
    svc.getRoadmap.and.returnValue(throwError(() => ({ status: 504 })));
    svc.getAuditBlanc.and.returnValue(throwError(() => ({ status: 504 })));
    svc.listEvidence.and.returnValue(of([]));
    [svc.addSection, svc.updateSection, svc.deleteSection,
      svc.addClause, svc.updateClause, svc.deleteClause,
      svc.addRequirement, svc.updateRequirement, svc.deleteRequirement]
      .forEach(spy => spy.and.returnValue(of(undefined)));

    dialog = jasmine.createSpyObj<MatDialog>('MatDialog', ['open']);
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);
    extras = jasmine.createSpyObj<StandardsExtrasService>(
      'StandardsExtrasService', ['mockAuditHistory', 'runMockAudit']);
    extras.mockAuditHistory.and.returnValue(of([]));
    extras.runMockAudit.and.returnValue(of(run()));
    documents = jasmine.createSpyObj<DocumentsService>('DocumentsService', ['search', 'uploadPolicy', 'get']);
    documents.get.and.returnValue(throwError(() => ({ status: 404 })));
    documents.search.and.returnValue(of({ content: [], totalElements: 0, totalPages: 0, number: 0, size: 0 }));
    documents.uploadPolicy.and.returnValue(of({ maxFileMb: 50, allowedTypes: [], allowedExtensions: ['pdf', 'png'] }));
    suggestions = jasmine.createSpyObj<StandardsSuggestionsService>('StandardsSuggestionsService',
      ['analyze', 'analysis', 'runningAnalyses', 'forAdoption', 'accept', 'acceptAsPartial', 'refuse',
        'proposeForDocument', 'proposeForFile', 'sharedClauses', 'compareClauses', 'linkShared']);
    suggestions.sharedClauses.and.returnValue(of({ shared: [], toCompare: [] }));
    suggestions.proposeForDocument.and.returnValue(of(PROPOSAL));
    suggestions.proposeForFile.and.returnValue(of(PROPOSAL));
    suggestions.runningAnalyses.and.returnValue(of([]));
    suggestions.forAdoption.and.returnValue(of({ pending: [], compliance: null }));
    roles = undefined;

    await TestBed.configureTestingModule({
      declarations: [StandardsDetailComponent, RequirementProposalsComponent, SharedStandardsComponent],
      // FormsModule : la fiche pilote son formulaire de liaison de preuve en
      // ngModel, comme le fait StandardsModule.
      imports: [SharedModule, UiModule, FormsModule, StandardsSuggestionsSharedModule, NoopAnimationsModule],
      providers: [
        { provide: StandardsService, useValue: svc },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: snack },
        {
          provide: AuthService,
          useValue: {
            snapshot: () => ({ userId: 'u1', roles }),
            hasAnyRole: (wanted: string[]) => (roles ?? ['QUALITY_MANAGER']).some(r => wanted.includes(r))
          }
        },
        { provide: StandardsExtrasService, useValue: extras },
        { provide: DocumentsService, useValue: documents },
        { provide: StandardsSuggestionsService, useValue: suggestions },
        provideRouter([]),
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: { get: () => 'ad1' } } }
        }
      ]
    }).compileComponents();

    navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    fixture = TestBed.createComponent(StandardsDetailComponent);
    component = fixture.componentInstance;
    el = fixture.nativeElement as HTMLElement;
  });

  /** Le dialogue rend `value` ; `undefined` simule une annulation. */
  function dialogReturns(value: unknown): void {
    dialog.open.and.returnValue(
      { afterClosed: () => of(value) } as MatDialogRef<unknown, unknown>);
  }

  it('n\'ouvre l\'édition que sur un référentiel appartenant au tenant', () => {
    // Une norme livrée se maintient par migration : proposer de la modifier
    // promettrait une action que le serveur refusera de toute façon (403).
    svc.getStandardDetail.and.returnValue(of(detail({ owned: false })));
    fixture.detectChanges();
    expect(el.querySelector('.add-section-btn')).toBeNull();
    expect(el.querySelector('.edit-requirement-btn')).toBeNull();

    svc.getStandardDetail.and.returnValue(of(detail({ owned: true })));
    component.ngOnInit();
    fixture.detectChanges();
    expect(el.querySelector('.add-section-btn')).not.toBeNull();
    expect(el.querySelector('.add-clause-btn')).not.toBeNull();
    expect(el.querySelector('.add-requirement-btn')).not.toBeNull();
  });

  it('dit quoi faire devant un référentiel vide', () => {
    // C'est l'état NORMAL à la création : l'écran doit inviter, pas donner
    // l'impression d'un chargement raté.
    svc.getStandardDetail.and.returnValue(of(detail({ sections: [] })));
    fixture.detectChanges();

    expect(el.querySelector('.tree-empty')!.textContent)
      .toContain('saisissez celles de votre procédure');
  });

  it('recharge la fiche après un ajout, sans la reconstruire à la main', () => {
    fixture.detectChanges();
    dialogReturns({ code: '2', title: 'Réalisation' });
    svc.getStandardDetail.calls.reset();

    el.querySelector<HTMLButtonElement>('.add-section-btn')!.click();

    expect(svc.addSection).toHaveBeenCalledWith('s1', { code: '2', title: 'Réalisation' });
    // Reconstruire l'arbre côté client ferait diverger l'écran de la base au
    // premier cas non prévu (ordre, code normalisé par le serveur).
    expect(svc.getStandardDetail).toHaveBeenCalledWith('s1');
  });

  it('n\'écrit rien quand la saisie est abandonnée', () => {
    fixture.detectChanges();
    dialogReturns(undefined);

    component.addSection();
    component.editSection(SECTION);
    component.addClause(SECTION);
    component.editClause(CLAUSE);
    component.addRequirement(CLAUSE);
    component.editRequirement(REQUIREMENT);

    expect(svc.addSection).not.toHaveBeenCalled();
    expect(svc.updateSection).not.toHaveBeenCalled();
    expect(svc.addClause).not.toHaveBeenCalled();
    expect(svc.updateClause).not.toHaveBeenCalled();
    expect(svc.addRequirement).not.toHaveBeenCalled();
    expect(svc.updateRequirement).not.toHaveBeenCalled();
  });

  it('adresse chaque écriture au bon niveau', () => {
    fixture.detectChanges();
    dialogReturns({ code: 'x', title: 'T', text: 'T', obligation: 'MUST' });

    component.editSection(SECTION);
    component.addClause(SECTION);
    component.editClause(CLAUSE);
    component.addRequirement(CLAUSE);
    component.editRequirement(REQUIREMENT);

    expect(svc.updateSection).toHaveBeenCalledWith('s1', 'sec1', jasmine.anything());
    expect(svc.addClause).toHaveBeenCalledWith('s1', 'sec1', jasmine.anything());
    expect(svc.updateClause).toHaveBeenCalledWith('s1', 'c1', jasmine.anything());
    expect(svc.addRequirement).toHaveBeenCalledWith('s1', 'c1', jasmine.anything());
    expect(svc.updateRequirement).toHaveBeenCalledWith('s1', 'r1', jasmine.anything());
  });

  it('dit ce que la suppression emporte avant de l\'exécuter', () => {
    fixture.detectChanges();
    const ask = spyOn(window, 'confirm').and.returnValue(true);

    component.deleteSection(SECTION);

    // La question NOMME ce qui part : « êtes-vous sûr ? » ne se lit plus.
    expect(ask.calls.mostRecent().args[0]).toContain('1');
    expect(svc.deleteSection).toHaveBeenCalledWith('s1', 'sec1');
  });

  it('ne supprime rien si la confirmation est refusée', () => {
    fixture.detectChanges();
    spyOn(window, 'confirm').and.returnValue(false);

    component.deleteSection(SECTION);
    component.deleteClause(CLAUSE);
    component.deleteRequirement(REQUIREMENT);

    expect(svc.deleteSection).not.toHaveBeenCalled();
    expect(svc.deleteClause).not.toHaveBeenCalled();
    expect(svc.deleteRequirement).not.toHaveBeenCalled();
  });

  it('supprime clause et exigence quand la confirmation est donnée', () => {
    fixture.detectChanges();
    spyOn(window, 'confirm').and.returnValue(true);

    component.deleteClause(CLAUSE);
    component.deleteRequirement(REQUIREMENT);

    expect(svc.deleteClause).toHaveBeenCalledWith('s1', 'c1');
    expect(svc.deleteRequirement).toHaveBeenCalledWith('s1', 'r1');
  });

  [
    { status: 409, expected: 'déjà pris' },
    { status: 403, expected: 'plateforme' },
    { status: 500, expected: 'impossible' }
  ].forEach(({ status, expected }) => {
    it(`explique le refus ${status} par le geste qu'il appelle`, () => {
      fixture.detectChanges();
      dialogReturns({ code: '1', title: 'Doublon' });
      svc.addSection.and.returnValue(throwError(() => ({ status })));
      svc.getStandardDetail.calls.reset();

      component.addSection();

      expect(snack.open.calls.mostRecent().args[0]).toContain(expected);
      // Rien n'a changé côté serveur : inutile de relire la fiche.
      expect(svc.getStandardDetail).not.toHaveBeenCalled();
    });
  });

  describe('preuve documentaire et suggestions de rattachement (ADR 0165)', () => {

    const DOC = { id: 'doc1', code: 'PQ-01', title: 'Politique qualité' } as DocumentResponse;

    function linked(over: Partial<EvidenceResponse> = {}): EvidenceResponse {
      return {
        id: 'ev1', tenantStandardId: 'ad1', requirementId: 'r1', requirementCode: 'r1',
        evidenceType: 'DOCUMENT', evidenceRefId: 'doc1', linkedBy: 'u1', linkedAt: '2026-12-18T09:00:00Z',
        ...over
      };
    }

    function link(): void {
      component.linkRequirementId = 'r1';
      component.linkEvidence();
    }

    function analysis(over: Partial<AnalysisView> = {}): AnalysisView {
      return {
        id: 'an1', adoptionId: 'ad1', evidenceId: 'ev1', status: 'RUNNING', outcome: null, proposed: 0,
        tooWeak: 0, failure: null, startedAt: '2026-12-20T09:00:00Z', finishedAt: null, ...over
      };
    }

    function pending(over: Partial<EvidenceSuggestion> = {}): EvidenceSuggestion {
      return {
        id: 'sg1', status: 'PENDING', sourceEvidenceId: 'ev1', documentId: 'doc1',
        documentTitle: 'Politique qualité', documentVersionId: 'v1', documentVersionNumber: 1,
        documentVersionStatus: 'PUBLISHED', documentSigned: false,
        sourceStandardCode: 'pro-002', sourceClauseCode: '1.1',
        targetStandardCode: 'iso-14001', targetClauseCode: '5.2', linkType: 'EQUIVALENT', linkConfidence: 95,
        verdict: 'FITS', confidence: 84, justification: 'Couvre la politique.', passage: 'Nous protégeons',
        passagePage: 1, missing: [], textTruncated: false, createdAt: '2026-12-20T09:03:00Z',
        decidedAt: null, refusalReason: null, ...over
      };
    }

    function ouvrirPreuves(): void {
      fixture.detectChanges();
      component.selectedTab = 5;
      fixture.detectChanges();
    }

    it('propose les documents de la GED et transmet celui choisi', () => {
      documents.search.and.returnValue(of({ content: [DOC], totalElements: 1, totalPages: 1, number: 0, size: 1 }));
      svc.linkEvidence.and.returnValue(of(linked()));
      suggestions.analyze.and.returnValue(of(analysis({ status: 'DONE', outcome: 'NO_CANDIDATE', finishedAt: 'x' })));
      fixture.detectChanges();
      expect(component.gedDocuments).toEqual([DOC]);

      component.linkDocumentId = 'doc1';
      link();

      expect(svc.linkEvidence).toHaveBeenCalledWith('ad1', jasmine.objectContaining({ evidenceRefId: 'doc1' }));
      expect(component.linkDocumentId).toBe('');
      expect(component.analysisNotes[0].text).toContain('rien à analyser');
    });

    it('transmet la pièce choisie pour tout type de preuve, sans analyse hors document', () => {
      svc.linkEvidence.and.returnValue(of(linked({ evidenceType: 'AUDIT' })));
      fixture.detectChanges();
      component.linkEvidenceType = 'AUDIT';
      component.linkDocumentId = 'doc1';
      link();

      expect(svc.linkEvidence).toHaveBeenCalledWith('ad1', jasmine.objectContaining({ evidenceType: 'AUDIT', evidenceRefId: 'doc1' }));
      expect(suggestions.analyze).not.toHaveBeenCalled();
      expect(component.canAnalyze).toBeFalse();
    });

    it('sans la case « Analyser avec l\'IA », la preuve est liée sans analyse', () => {
      svc.linkEvidence.and.returnValue(of(linked()));
      fixture.detectChanges();
      component.analyzeWithAi = false;
      component.linkDocumentId = 'doc1';
      link();
      expect(svc.linkEvidence).toHaveBeenCalled();
      expect(suggestions.analyze).not.toHaveBeenCalled();
    });

    it('une analyse longue s\'affiche « en cours », se relit, puis montre les suggestions sur place', fakeAsync(() => {
      svc.linkEvidence.and.returnValue(of(linked()));
      suggestions.analyze.and.returnValue(of(analysis()));
      suggestions.analysis.and.returnValue(of(analysis()));
      ouvrirPreuves();
      component.linkDocumentId = 'doc1';
      link();
      fixture.detectChanges();

      expect(suggestions.analyze).toHaveBeenCalledWith('ad1', 'ev1');
      expect(un('analyses')!.textContent).toContain('Analyse IA en cours');
      expect(un('badge-analyse')).not.toBeNull();

      tick(5000);
      expect(suggestions.analysis).toHaveBeenCalledWith('an1');
      expect(component.runningCount).toBe(1);

      suggestions.analysis.and.returnValue(of(analysis({ status: 'DONE', outcome: 'PROPOSED', proposed: 1,
        finishedAt: '2026-12-20T09:03:02Z' })));
      suggestions.forAdoption.and.returnValue(of({ pending: [pending()],
        compliance: { adoptionId: 'ad1', standardCode: 'pro-002', provenPercent: 40, pendingPoints: 0, pendingSuggestions: 0 } }));
      tick(5000);
      fixture.detectChanges();

      expect(component.runningCount).toBe(0);
      expect(un('analyses')!.textContent).toContain('1 suggestion(s) à valider ci-dessous');
      expect(un('badge-analyse')).toBeNull();
      expect(un('badge-suggestions')!.textContent!.trim()).toBe('1');
      expect(un('suggestions-norme')!.textContent).toContain('ISO 14001 §5.2');
      expect(el.querySelector('qos-suggestion-card')!.textContent).toContain('Couvre la politique.');

      const calls = suggestions.analysis.calls.count();
      tick(15000);
      expect(suggestions.analysis.calls.count()).toBe(calls);
      discardPeriodicTasks();
    }));

    it('retrouve après un rechargement une analyse encore en cours, et cesse de relire en quittant', fakeAsync(() => {
      suggestions.runningAnalyses.and.returnValue(of([analysis()]));
      suggestions.analysis.and.returnValue(of(analysis()));
      fixture.detectChanges();
      expect(component.runningCount).toBe(1);

      fixture.destroy();
      tick(10000);
      expect(suggestions.analysis).not.toHaveBeenCalled();
    }));

    it('dit pourquoi une analyse n\'a rien donné ou n\'a pas abouti', () => {
      svc.linkEvidence.and.returnValue(of(linked()));
      fixture.detectChanges();
      const cases: [Partial<AnalysisView>, string][] = [
        [{ status: 'DONE', outcome: 'DOCUMENT_UNREADABLE' }, 'une image ou un scan ne produit aucune suggestion'],
        [{ status: 'DONE', outcome: 'NOTHING_TO_PROPOSE' }, "aucune clause d'une autre norme"],
        [{ status: 'FAILED', failure: 'SATURATED' }, "Trop d'analyses"],
        [{ status: 'FAILED', failure: 'TENANT_BUSY' }, "Trop d'analyses"],
        [{ status: 'FAILED', failure: 'EXPIRED' }, 'dépassé son délai'],
        [{ status: 'FAILED', failure: 'ERROR' }, "n'a pas abouti"]
      ];
      cases.forEach(([over, text], i) => {
        suggestions.analyze.and.returnValue(of(analysis({ id: 'an' + i, finishedAt: 'x', ...over })));
        component.linkDocumentId = 'doc1';
        link();
        expect(component.analysisNotes[0].text).toContain(text);
      });
      expect(component.runningCount).toBe(0);
    });

    it('garde le rattachement quand l\'analyse ne peut pas être lancée', () => {
      svc.linkEvidence.and.returnValue(of(linked()));
      suggestions.analyze.and.returnValue(throwError(() => ({ status: 502 })));
      fixture.detectChanges();
      component.linkDocumentId = 'doc1';
      link();

      expect(component.analysisNotes[0].text).toContain("n'a pas pu être lancée");
      expect(component.linking).toBeFalse();
      expect(snack.open.calls.mostRecent().args[0]).toContain('Preuve liée');
    });

    it('propose les exigences proches de la pièce, et oublie celle retenue quand la pièce change', () => {
      ouvrirPreuves();
      component.linkDocumentId = 'doc1';
      fixture.detectChanges();
      expect(suggestions.proposeForDocument).toHaveBeenCalledOnceWith('ad1', 'doc1');
      un('exigences-proches')!.querySelector<HTMLButtonElement>('.proposals__item')!.click();
      expect(component.linkRequirementId).toBe('r1');

      const file = new File(['x'], 'PV.pdf', { type: 'application/pdf' });
      component.evidenceSource = 'UPLOAD';
      component.onFileChosen({ target: { files: [file] } } as unknown as Event);
      fixture.detectChanges();
      expect(component.linkRequirementId).toBe('');
      expect(suggestions.proposeForFile).toHaveBeenCalledOnceWith('ad1', file);
      expect(svc.linkEvidence).not.toHaveBeenCalled();
    });

    const SHARED: SharedClause = {
      adoptionId: 'ems', standardCode: 'iso-14001', standardName: 'ISO 14001', clauseCode: '7.2',
      clauseTitle: 'Compétences', origin: 'CATALOGUE',
      requirements: [{ id: 'e72', code: '7.2', clauseTitle: 'Compétences', text: 'Assurer la compétence' }]
    };

    it('lie la pièce aux autres normes cochées, puis lance l\'analyse', () => {
      suggestions.sharedClauses.and.returnValue(of({ shared: [SHARED], toCompare: [] }));
      suggestions.linkShared.and.returnValue(of({ created: 1 }));
      suggestions.analyze.and.returnValue(of(analysis({ status: 'DONE', outcome: 'NO_CANDIDATE', finishedAt: 'x' })));
      svc.linkEvidence.and.returnValue(of(linked()));
      ouvrirPreuves();
      component.linkRequirementId = 'r1';
      fixture.detectChanges();
      expect(suggestions.sharedClauses).not.toHaveBeenCalled();

      component.linkDocumentId = 'doc1';
      fixture.detectChanges();
      expect(suggestions.sharedClauses).toHaveBeenCalledOnceWith('ad1', 'r1');
      un('norme-partagee')!.querySelector<HTMLInputElement>('input')!.click();
      component.linkNote = 'PV';
      component.linkEvidence();

      expect(suggestions.linkShared).toHaveBeenCalledOnceWith('doc1', 'PV', [SHARED]);
      expect(suggestions.linkShared).toHaveBeenCalledBefore(suggestions.analyze);
      expect(snack.open.calls.mostRecent().args[0]).toContain('1 exigence(s) d\'autres normes');
      fixture.detectChanges();
      expect(component.sharedPicks).toEqual([]);
    });

    it('un fichier déposé se lie aussi ; un échec sur les autres normes se dit sans perdre la preuve', () => {
      suggestions.linkShared.and.returnValue(throwError(() => ({ status: 409 })));
      suggestions.analyze.and.returnValue(of(analysis({ status: 'DONE', outcome: 'NO_CANDIDATE', finishedAt: 'x' })));
      svc.uploadEvidence.and.returnValue(of({ evidenceId: 'ev1', requirementId: 'r1', requirementCode: '1.1.1',
        documentId: 'doc9', documentCode: 'PRV-1', documentTitle: 'PV', fileName: 'PV.pdf', image: false }));
      fixture.detectChanges();
      component.evidenceSource = 'UPLOAD';
      component.uploadFile = new File(['x'], 'PV.pdf', { type: 'application/pdf' });
      component.sharedPicks = [SHARED];
      link();

      expect(suggestions.linkShared).toHaveBeenCalledOnceWith('doc9', undefined, [SHARED]);
      expect(snack.open.calls.mostRecent().args[0]).toContain('mais pas aux autres normes');
      expect(suggestions.analyze).toHaveBeenCalledWith('ad1', 'ev1');
    });

    it('garde une exigence choisie à la main quand la pièce change, et ne lit pas une image', () => {
      ouvrirPreuves();
      component.linkRequirementId = 'r1';
      component.forgetProposal();
      expect(component.linkRequirementId).toBe('r1');

      component.linkRequirementId = '';
      component.evidenceSource = 'UPLOAD';
      component.onFileChosen({ target: { files: [new File(['x'], 'photo.png', { type: 'image/png' })] } } as unknown as Event);
      fixture.detectChanges();
      expect(suggestions.proposeForFile).not.toHaveBeenCalled();
    });

    it('refuse une preuve sans pièce, accepte un lien, et dit le refus du serveur', () => {
      svc.linkEvidence.and.returnValue(of(linked({ evidenceRefId: undefined })));
      fixture.detectChanges();
      component.linkUri = '   ';
      link();
      expect(svc.linkEvidence).not.toHaveBeenCalled();
      expect(snack.open.calls.mostRecent().args[0]).toContain('Joignez la preuve');

      component.linkUri = ' https://exemple.fr/pv ';
      link();
      expect(svc.linkEvidence).toHaveBeenCalledWith('ad1', jasmine.objectContaining({ evidenceUri: 'https://exemple.fr/pv' }));
      expect(suggestions.analyze).not.toHaveBeenCalled();

      svc.linkEvidence.and.returnValue(throwError(() => ({ status: 422 })));
      component.linkUri = 'https://exemple.fr/pv';
      link();
      expect(snack.open.calls.mostRecent().args[0]).toContain('Joignez la preuve');
    });

    it('ouvre le document d\'une preuve liée au lieu de montrer son identifiant', () => {
      documents.search.and.returnValue(of({ content: [DOC], totalElements: 1, totalPages: 1, number: 0, size: 1 }));
      svc.listEvidence.and.returnValue(of([
        linked({ evidenceType: 'AUDIT' }), linked({ id: 'ev2', evidenceRefId: 'doc-hors-page' }),
        linked({ id: 'ev3', evidenceType: 'CAPA', evidenceRefId: 'capa-1' }),
        linked({ id: 'ev4', evidenceType: 'AUDIT', evidenceRefId: 'doc-ancien' })
      ]));
      documents.get.and.callFake((id: string) => id === 'doc-ancien'
        ? of({ id, code: 'PRV-9', title: 'PV audit' } as DocumentResponse) : throwError(() => ({ status: 404 })));
      ouvrirPreuves();
      const table = (fixture.nativeElement as HTMLElement).querySelector('.evidence-table')!;
      const liens = Array.from(table.querySelectorAll<HTMLAnchorElement>('a.evid-doc'));
      expect(liens.map(a => a.textContent!.trim())).toEqual(['PQ-01 — Politique qualité', 'Ouvrir le document', 'PRV-9 — PV audit']);
      expect(documents.get).toHaveBeenCalledTimes(3);
      expect(liens[0].getAttribute('href')).toBe('/documents/doc1');
      expect(table.querySelector('code')!.textContent).toContain('capa-1');
    });

    it('téléverse un fichier pour un audit sans lancer d\'analyse', () => {
      svc.uploadEvidence.and.returnValue(of({ evidenceId: 'ev8', requirementId: 'r1', requirementCode: '1.1.1',
        documentId: 'doc8', documentCode: 'PRV-1', documentTitle: 'PV', fileName: 'PV.pdf', image: false }));
      fixture.detectChanges();
      component.linkEvidenceType = 'AUDIT';
      component.evidenceSource = 'UPLOAD';
      const file = new File(['%PDF-1.7'], 'PV.pdf', { type: 'application/pdf' });
      component.onFileChosen({ target: { files: [file] } } as unknown as Event);
      link();
      expect(svc.uploadEvidence).toHaveBeenCalledWith('ad1', 'r1', 'AUDIT', file, undefined);
      expect(suggestions.analyze).not.toHaveBeenCalled();
    });

    it('téléverse un fichier dans la GED, le lie comme preuve puis l\'analyse', () => {
      const up: UploadedEvidence = { evidenceId: 'ev7', requirementId: 'r1', requirementCode: '1.1.1',
        documentId: 'doc7', documentCode: 'PRV-20261220-091542-A1B2C3', documentTitle: 'PV', fileName: 'PV.pdf', image: false };
      svc.uploadEvidence.and.returnValue(of(up));
      suggestions.analyze.and.returnValue(of(analysis({ evidenceId: 'ev7' })));
      fixture.detectChanges();
      expect(component.uploadAccept).toBe('.pdf,.png');

      component.evidenceSource = 'UPLOAD';
      component.linkRequirementId = 'r1';
      component.linkNote = 'Revue 2026';
      component.linkEvidence();
      expect(svc.uploadEvidence).not.toHaveBeenCalled();
      expect(snack.open.calls.mostRecent().args[0]).toContain('Choisissez un fichier');

      const file = new File(['%PDF-1.7'], 'PV.pdf', { type: 'application/pdf' });
      component.onFileChosen({ target: { files: [file] } } as unknown as Event);
      component.linkEvidence();

      expect(svc.uploadEvidence).toHaveBeenCalledWith('ad1', 'r1', 'DOCUMENT', file, 'Revue 2026');
      expect(svc.linkEvidence).not.toHaveBeenCalled();
      expect(snack.open.calls.mostRecent().args[0]).toContain('PRV-20261220-091542-A1B2C3');
      expect(suggestions.analyze).toHaveBeenCalledWith('ad1', 'ev7');
      expect(component.uploadFile).toBeNull();
      expect(component.analysisNotes[0].requirementCode).toBe('1.1.1');
    });

    it('prévient qu\'une image ne produit aucune suggestion', () => {
      ouvrirPreuves();
      component.linkEvidenceType = 'DOCUMENT';
      component.evidenceSource = 'UPLOAD';
      component.onFileChosen({ target: { files: [new File(['x'], 'photo.JPG', { type: '' })] } } as unknown as Event);
      fixture.detectChanges();
      expect(component.uploadIsImage).toBeTrue();
      expect(un('avertissement-image')!.textContent).toContain('Une image ne produit aucune suggestion');

      component.onFileChosen({ target: { files: [new File(['x'], 'scan', { type: 'image/png' })] } } as unknown as Event);
      expect(component.uploadIsImage).toBeTrue();
      component.onFileChosen({ target: { files: [new File(['x'], 'note.pdf', { type: 'application/pdf' })] } } as unknown as Event);
      expect(component.uploadIsImage).toBeFalse();
      component.onFileChosen({ target: { files: [] } } as unknown as Event);
      expect(component.uploadIsImage).toBeFalse();
    });

    it('dit pourquoi un dépôt est refusé', () => {
      fixture.detectChanges();
      component.evidenceSource = 'UPLOAD';
      component.onFileChosen({ target: { files: [new File(['x'], 'a.pdf')] } } as unknown as Event);
      const cases: [unknown, string][] = [
        [{ status: 403 }, 'pilotage qualité'],
        [{ status: 409, error: { type: 'https://qualitos.io/errors/adoption-conflict' } }, 'déjà lié à cette exigence'],
        [{ status: 409, error: { type: 'https://qualitos.io/errors/adoption-invalid-state' } }, "n'a pas pu être déposé"],
        [{ status: 413 }, 'dépasse la taille'],
        [{ status: 400, error: { detail: 'File content does not match its type' } }, 'File content does not match its type'],
        [{ status: 500 }, "n'a pas pu être déposé"]
      ];
      cases.forEach(([err, text]) => {
        svc.uploadEvidence.and.returnValue(throwError(() => err));
        component.linkRequirementId = 'r1';
        component.linkEvidence();
        expect(snack.open.calls.mostRecent().args[0]).toContain(text);
        expect(component.linking).toBeFalse();
      });
    });

    it('montre prouvé et suggéré en attente dans l\'alignement global, sans changer le prouvé', () => {
      suggestions.forAdoption.and.returnValue(of({ pending: [],
        compliance: { adoptionId: 'ad1', standardCode: 'pro-002', provenPercent: 40, pendingPoints: 20, pendingSuggestions: 2 } }));
      fixture.detectChanges();
      const kpi = un('kpi-suggere')!.textContent!;
      expect(kpi).toContain('Prouvé 40 %');
      expect(kpi).toContain('+20 points (2 suggestion(s))');
      expect(un('kpi-alignement')!.textContent).toContain('Une suggestion en attente ne compte jamais');
    });

    it('décide sur place : accepter, accepter comme partielle, refuser avec motif', () => {
      suggestions.forAdoption.and.returnValue(of({ pending: [pending(), pending({ id: 'sg2', verdict: 'PARTIAL', missing: ['Prévention'] })],
        compliance: null }));
      suggestions.accept.and.returnValue(of(pending({ status: 'ACCEPTED' })));
      suggestions.acceptAsPartial.and.returnValue(of(pending({ status: 'ACCEPTED_PARTIAL' })));
      suggestions.refuse.and.returnValue(of(pending({ status: 'REFUSED' })));
      fixture.detectChanges();
      expect(component.selectedSuggestion!.id).toBe('sg1');
      expect(component.pendingBadgeLabel).toContain('2 suggestion(s) en attente');

      component.acceptSuggestion();
      expect(suggestions.accept).toHaveBeenCalledWith('sg1');
      expect(suggestions.forAdoption).toHaveBeenCalledTimes(2);

      component.selectSuggestion(component.pendingSuggestions[1]);
      component.acceptSuggestionAsPartial();
      expect(suggestions.acceptAsPartial).toHaveBeenCalledWith('sg2');

      component.selectSuggestion(component.pendingSuggestions[0]);
      component.refuseSuggestion('OUT_OF_SCOPE');
      expect(suggestions.refuse).toHaveBeenCalledWith('sg1', 'OUT_OF_SCOPE');
    });

    it('une lecture en échec ne casse pas l\'onglet : politique, analyses en cours, suggestions, relecture', fakeAsync(() => {
      spyOn(console, 'warn');
      documents.uploadPolicy.and.returnValue(throwError(() => ({ status: 503 })));
      suggestions.runningAnalyses.and.returnValue(throwError(() => ({ status: 503 })));
      suggestions.forAdoption.and.returnValue(throwError(() => ({ status: 503 })));
      fixture.detectChanges();
      expect(component.uploadAccept).toBe('');
      expect(component.pendingSuggestions).toEqual([]);
      expect(component.selectedSuggestion).toBeNull();

      svc.linkEvidence.and.returnValue(of(linked()));
      suggestions.analyze.and.returnValue(of(analysis()));
      suggestions.analysis.and.returnValue(throwError(() => ({ status: 502 })));
      component.linkDocumentId = 'doc1';
      link();
      tick(5000);
      expect(component.runningCount).toBe(1);
      expect(console.warn).toHaveBeenCalledWith('[standards-detail] analysis poll failed', 502);

      component.analysisNotes = [];
      tick(5000);
      const calls = suggestions.analysis.calls.count();
      tick(10000);
      expect(suggestions.analysis.calls.count()).toBe(calls);
      discardPeriodicTasks();
    }));

    it('une analyse retrouvée après rechargement garde la sélection et relit sans exigence connue', fakeAsync(() => {
      suggestions.runningAnalyses.and.returnValue(of([analysis()]));
      suggestions.analysis.and.returnValue(of(analysis({ status: 'DONE', outcome: 'PROPOSED', proposed: 2, finishedAt: 'x' })));
      suggestions.forAdoption.and.returnValue(of({ pending: [pending(), pending({ id: 'sg2' })], compliance: null }));
      fixture.detectChanges();
      component.selectSuggestion(component.pendingSuggestions[1]);
      component.analysisNotes = component.analysisNotes.map(n => ({ ...n, analysisId: 'autre' }));
      tick(5000);
      expect(suggestions.analysis).toHaveBeenCalledWith('autre');
      expect(suggestions.forAdoption).toHaveBeenCalledTimes(2);
      expect(component.selectedSuggestion!.id).toBe('sg2');
      discardPeriodicTasks();
    }));

    it('deux analyses en cours partagent une seule relecture ; un résultat immédiat recharge les suggestions', fakeAsync(() => {
      svc.linkEvidence.and.returnValue(of(linked()));
      suggestions.analyze.and.returnValues(of(analysis({ id: 'a1' })), of(analysis({ id: 'a2' })),
        of(analysis({ id: 'a3', status: 'DONE', outcome: 'PROPOSED', proposed: 1, finishedAt: 'x' })));
      suggestions.analysis.and.callFake(id => of(analysis({ id })));
      fixture.detectChanges();
      for (let i = 0; i < 3; i++) {
        component.linkDocumentId = 'doc1';
        link();
      }
      expect(component.runningCount).toBe(2);
      expect(suggestions.forAdoption).toHaveBeenCalledTimes(2);

      tick(5000);
      expect(suggestions.analysis).toHaveBeenCalledTimes(2);
      discardPeriodicTasks();
    }));

    it('ne décide rien sans suggestion choisie ni pendant une décision', () => {
      fixture.detectChanges();
      component.acceptSuggestion();
      expect(suggestions.accept).not.toHaveBeenCalled();
      component.selectSuggestion(pending());
      component.deciding = true;
      component.acceptSuggestion();
      expect(suggestions.accept).not.toHaveBeenCalled();
    });

    it('rapporte le refus du serveur sur une décision', () => {
      suggestions.forAdoption.and.returnValue(of({ pending: [pending()], compliance: null }));
      fixture.detectChanges();
      suggestions.accept.and.returnValue(throwError(() => ({ status: 409, error: { detail: 'Déjà décidée' } })));
      component.acceptSuggestion();
      expect(snack.open.calls.mostRecent().args[0]).toBe('Déjà décidée');
      suggestions.accept.and.returnValue(throwError(() => ({ status: 500 })));
      component.acceptSuggestion();
      expect(snack.open.calls.mostRecent().args[0]).toContain("n'a pas pu être enregistrée");
      expect(component.deciding).toBeFalse();
    });

    it('une GED illisible laisse la liste vide', () => {
      documents.search.and.returnValue(throwError(() => ({ status: 500 })));
      fixture.detectChanges();
      expect(component.gedDocuments).toEqual([]);
    });
  });

  describe('audit blanc', () => {

    it("lance un audit blanc IA depuis la fiche et ouvre son rapport", () => {
      ouvrirAuditBlanc();
      expect(extras.mockAuditHistory).toHaveBeenCalledWith('ad1');
      expect(un('audit-ia-vide')).not.toBeNull();

      un('lancer-audit-ia')!.click();

      expect(extras.runMockAudit).toHaveBeenCalledWith('ad1');
      expect(navigate).toHaveBeenCalledWith(['/standards-ims', 'audit-blanc-ia', 'ad1', 'r9']);
      expect(component.mockAuditRunning).toBeFalse();
    });

    it('relit les audits blancs deja passes, du plus recent au plus ancien', () => {
      extras.mockAuditHistory.and.returnValue(of([run(), run({ id: 'r8', readiness: 51.6 })]));
      ouvrirAuditBlanc();

      expect(un('audit-ia-vide')).toBeNull();
      const lignes = el.querySelectorAll('[data-test="audit-ia-historique"] li');
      expect(lignes.length).toBe(2);
      expect(lignes[0].textContent).toContain('72 %');
      expect(lignes[1].textContent).toContain('52 %');
      expect(lignes[0].textContent).toContain('3');

      (lignes[1].querySelector('button') as HTMLElement).click();
      expect(navigate).toHaveBeenCalledWith(['/standards-ims', 'audit-blanc-ia', 'ad1', 'r8']);
    });

    [
      { status: 409, attendu: 'aucune clause exploitable' },
      { status: 403, attendu: 'pilotage qualité' },
      // 500 : le message commun de la plateforme prend le dessus sur le repli local.
      { status: 500, attendu: 'Erreur serveur' }
    ].forEach(({ status, attendu }) => {
      it(`dit pourquoi l'audit blanc IA est refusé (${status})`, () => {
        extras.runMockAudit.and.returnValue(throwError(() => ({ status })));
        ouvrirAuditBlanc();

        un('lancer-audit-ia')!.click();
        fixture.detectChanges();

        expect(un('audit-ia-erreur')?.textContent).toContain(attendu);
        // Rien n'a ete produit : on ne navigue pas vers un rapport inexistant.
        expect(navigate).not.toHaveBeenCalled();
        expect(component.mockAuditRunning).toBeFalse();
      });
    });

    it("ne propose pas le lancement a qui n'a pas le role, et le serveur reste juge", () => {
      roles = ['user'];
      ouvrirAuditBlanc();
      expect(component.canRunMockAudit).toBeFalse();
      expect(un('lancer-audit-ia')).toBeNull();

      // Sans role lisible (dev, claims absents) on n'ampute pas l'ecran.
      roles = undefined;
      component.ngOnInit();
      ouvrirAuditBlanc();
      expect(component.canRunMockAudit).toBeTrue();
      expect(un('lancer-audit-ia')).not.toBeNull();
    });

    it("explique pourquoi l'audit blanc IA manque sur une norme fermee a l'IA", () => {
      svc.getStandardDetail.and.returnValue(of(detail({ aiTextAllowed: false })));
      ouvrirAuditBlanc();
      expect(un('lancer-audit-ia')).toBeNull();
      expect(un('audit-ia-ferme')).not.toBeNull();
      component.linkEvidenceType = 'DOCUMENT';
      expect(component.canAnalyze).toBeFalse();
    });

    it("propose de relancer l'analyse d'ecarts quand elle a echoue", () => {
      ouvrirAuditBlanc();
      // getAuditBlanc rend 504 par defaut : l'onglet etait muet jusqu'ici.
      expect(component.auditFailed).toBeTrue();
      expect(un('audit-regles-echec')).not.toBeNull();

      const rapport: AuditBlancReport = {
        tenantStandardId: 'ad1', standardId: 's1', standardCode: 'ISO-9001',
        standardName: 'ISO 9001:2015', generatedAt: '2026-11-10T09:30:00Z',
        readinessScore: 80, totalRequirements: 12, coveredRequirements: 9,
        mustTotal: 10, mustCovered: 8, majorGaps: 0, minorGaps: 1, observations: 1,
        verdict: 'QUASI PRÊT', findings: []
      };
      svc.getAuditBlanc.and.returnValue(of(rapport));
      un('audit-regles-relancer')!.click();
      fixture.detectChanges();

      expect(component.auditFailed).toBeFalse();
      expect(un('audit-regles-echec')).toBeNull();
      expect(svc.getAuditBlanc).toHaveBeenCalledTimes(2);
    });
  });

  /**
   * Les mots d'un certificateur, et leurs critères (ADR 0120).
   *
   * <p>La fiche posait des codes bruts contre le texte d'une clause ISO :
   * « MUST » sur l'exigence, « CRITICAL » en rouge à cóté. Le premier n'est
   * traduit dans aucune langue ; le second n'existe dans aucune norme, et
   * l'œil en retenait une gravité que la plateforme n'avait pas constatée.
   */
  describe('les degrés, dans les mots de la norme', () => {

    it("dit le verbe de la norme au lieu du code de l'énumération", () => {
      fixture.detectChanges();

      const badge = un('req-obligation');
      expect(badge!.textContent!.trim()).toBe('Exigée');
      expect(badge!.textContent).not.toContain('MUST');
      expect(badge!.getAttribute('title')).toContain('doit');
    });

    it("nomme l'ordre de vérification en audit, et non une gravité « critique »", () => {
      svc.getStandardDetail.and.returnValue(of(detail({
        sections: [{ ...SECTION, clauses: [{ ...CLAUSE, requirements: [
          { ...REQUIREMENT, riskIfMissing: 'CRITICAL' } as RequirementDetail
        ] }] }] as SectionDetail[]
      })));
      fixture.detectChanges();

      const badge = un('req-audit-priority');
      expect(badge!.textContent!.trim()).toBe('À vérifier en premier');
      expect(badge!.textContent).not.toContain('CRITICAL');
      // Et l'étiquette dit elle-même ce qu'elle n'est pas.
      expect(badge!.getAttribute('title')).toContain('ISO 19011');
      expect(badge!.getAttribute('title')).toContain("gravité d'un constat");
    });

    it('définit les trois degrés là où le tableau des écarts les emploie', () => {
      svc.getAuditBlanc.and.returnValue(of({
        tenantStandardId: 'ad1', standardId: 's1', standardCode: 'ISO-9001',
        standardName: 'ISO 9001', generatedAt: '2026-11-14T08:00:00Z',
        readinessScore: 40, totalRequirements: 2, coveredRequirements: 0,
        mustTotal: 2, mustCovered: 0, majorGaps: 1, minorGaps: 0, observations: 0,
        verdict: 'NON PRÊT', findings: [{
          requirementId: 'r1', sectionCode: '1', clauseCode: '1.1',
          requirementCode: '1.1.1', requirementText: 'Le programme est revu',
          obligation: 'MUST', findingSeverity: 'MAJOR',
          remediationAction: 'Couvrir 1.1.1', remediationPriority: 1
        }]
      } as unknown as AuditBlancReport));
      ouvrirAuditBlanc();

      const legende = un('degres-definition')!.textContent!;
      // Le critère, pas seulement le mot : c'est ce qu'un client prépare.
      expect(legende).toContain('aucune preuve dans toute la clause');
      expect(legende).toContain('ISO/IEC 17021-1, 3.12');
      expect(legende).toContain("démontrée en partie");
      expect(legende).toContain("n'est pas une non-conformité");
      // Et jamais le quatrième degré inexistant.
      expect(legende).not.toContain('critique');
    });
  });

  describe('definition des indicateurs (regle 18.2 #8)', () => {

    it('dit la formule de chaque indicateur et montre son numerateur', () => {
      const align: AlignmentReport = {
        tenantStandardId: 'ad1', standardId: 's1', standardCode: 'ISO-9001',
        overallScore: 75, totalRequirements: 12, coveredRequirements: 9,
        totalMustRequirements: 10, coveredMustRequirements: 8, sections: []
      };
      svc.getAlignment.and.returnValue(of(align));
      svc.getAuditBlanc.and.returnValue(of({
        tenantStandardId: 'ad1', standardId: 's1', standardCode: 'ISO-9001',
        standardName: 'ISO 9001:2015', generatedAt: '2026-11-10T09:30:00Z',
        readinessScore: 80, totalRequirements: 12, coveredRequirements: 9,
        mustTotal: 10, mustCovered: 8, majorGaps: 0, minorGaps: 1, observations: 1,
        verdict: 'QUASI PRÊT', findings: []
      } as AuditBlancReport));
      const rm: RoadmapSummary = {
        tenantStandardId: 'ad1', totalStages: 19, doneStages: 6, inProgressStages: 2,
        skippedStages: 3, completionPercent: 37.5, stages: []
      };
      svc.getRoadmap.and.returnValue(of(rm));
      fixture.detectChanges();

      // Preparation : les MUST, et seulement eux.
      expect(un('kpi-preparation')?.textContent).toContain('8/10');
      expect(un('kpi-preparation')?.textContent).toContain('MUST couvertes ÷ MUST au total');
      // Alignement : toutes les exigences, sans ponderation.
      expect(un('kpi-alignement')?.textContent).toContain('9/12');
      expect(un('kpi-alignement')?.textContent).toContain('Chaque exigence pèse pareil');
      // Roadmap : les etapes ecartees sortent du denominateur (19 - 3 = 16).
      expect(un('kpi-roadmap')?.textContent).toContain('6/16');
      expect(un('kpi-roadmap')?.textContent).toContain('étapes applicables');
      // Ecarts : la frontiere majeure / mineure / observation est ecrite, avec
      // les termes de la certification -- pas une echelle inventee.
      expect(un('kpi-ecarts')?.textContent).toContain('Non-conformités majeures');
      expect(un('kpi-ecarts')?.textContent).toContain("risque est élevé ou critique");
      expect(un('kpi-ecarts')?.textContent).toContain('bloque le certificat');
      expect(un('kpi-ecarts')?.textContent).not.toContain('critiques');
      // Et le bareme du verdict, dans l'onglet audit blanc.
      component.selectedTab = 4;
      fixture.detectChanges();
      expect(un('verdict-bareme')?.textContent).toContain('≥ 95 %');
    });

    it('ne promet aucun numerateur quand le rapport ne se lit pas', () => {
      // getAlignment/getAuditBlanc/getRoadmap rendent 504 par defaut.
      fixture.detectChanges();
      expect(un('kpi-preparation')?.textContent).not.toContain('/');
      // La formule, elle, reste dite : elle ne depend pas des donnees.
      expect(un('kpi-preparation')?.textContent).toContain('MUST au total');
    });
  });
});
