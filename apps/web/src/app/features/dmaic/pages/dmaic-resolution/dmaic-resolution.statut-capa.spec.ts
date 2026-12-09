import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { MatDialog, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { provideRouter } from '@angular/router';
import { BehaviorSubject, of, throwError } from 'rxjs';

import { AuthService } from '../../../../core/auth/auth.service';
import { AuthzService } from '../../../../core/authz/authz.service';
import { provideDirectoryStub } from '../../../../core/directory/testing/directory.stub';
import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { UserPickerModule } from '../../../../shared/user-picker/user-picker.module';
import { CapaService } from '../../../capa/capa.service';
import { CapaActionStatus, CapaCaseResponse, CapaStatus } from '../../../capa/capa.types';
import {
  CapaCreateDialogData
} from '../../../capa/pages/capa-create-dialog/capa-create-dialog.component';
import { IshikawaService } from '../../../ishikawa/ishikawa.service';
import { DmaicService } from '../../dmaic.service';
import { DmaicPhase } from '../../dmaic.types';
import { IshikawaPage } from '../../../ishikawa/ishikawa.types';
import { DmaicResolutionService } from '../../resolution/dmaic-resolution.service';
import {
  ActionLine, ResolutionSheet, emptyContent
} from '../../resolution/dmaic-resolution.types';
import { DmaicResolutionComponent } from './dmaic-resolution.component';

const PROJET = '11111111-1111-4111-8111-111111111111';
const CAPA = '22222222-2222-4222-8222-222222222222';

/**
 * UNE ACTION DE PROJET TIENT SON STATUT DE SA CAPA (ADR 0151).
 *
 * <p>La fiche portait son propre menu de statut, et le dossier CAPA le sien.
 * Les deux divergeaient sans que rien ne le dise : une action close sur la
 * fiche pouvait rester en cours dans son dossier, où se trouvent la preuve, le
 * verdict d'efficacité et la trace opposable. Le rapport client lisait alors un
 * état que le registre démentait.
 *
 * <p>Le dossier décide : c'est lui qui porte le travail. La fiche LIT son
 * statut, et les deux gestes — « Démarrer », « Terminer » — agissent par la
 * route du module CAPA, dont les règles et les droits restent chez lui. Rien
 * n'est poussé dans l'autre sens : le statut d'un dossier se dérive de ses
 * actions (ADR 0117), et la fiche ne le contourne pas.
 */
describe('DmaicResolutionComponent — le statut vient du dossier CAPA', () => {

  let fixture: ComponentFixture<DmaicResolutionComponent>;
  let component: DmaicResolutionComponent;
  let svc: jasmine.SpyObj<DmaicResolutionService>;
  let capa: jasmine.SpyObj<CapaService>;
  let snack: jasmine.SpyObj<MatSnackBar>;
  let dialog: jasmine.SpyObj<MatDialog>;

  const hote = (): HTMLElement => fixture.nativeElement as HTMLElement;
  const un = (sel: string) => hote().querySelector<HTMLElement>(`[data-test="${sel}"]`);

  function dossier(
    actionStatus: CapaActionStatus = 'PENDING',
    caseStatus: CapaStatus = 'OPEN'
  ): CapaCaseResponse {
    return {
      id: CAPA, reference: 'CAPA-2026-0042', title: 'Changer le joint',
      status: caseStatus, criticity: 'MEDIUM',
      sourceType: 'DMAIC_PROJECT', sourceReference: 'Rebut ligne A',
      createdAt: '2026-12-01T08:00:00Z', updatedAt: '2026-12-01T08:00:00Z',
      actions: [{
        id: 'act-1', capaCaseId: CAPA, nature: 'CORRECTIVE', description: 'Changer le joint',
        status: actionStatus, createdAt: '2026-12-01T08:00:00Z', updatedAt: '2026-12-01T08:00:00Z'
      }]
    } as unknown as CapaCaseResponse;
  }

  function ligne(capaId: string | null): ActionLine {
    return {
      createdOn: null, action: 'Changer le joint', responsible: null, status: 'OPEN',
      plannedOn: null, doneOn: null, percent: 0, notes: null, capaId, containment: false
    };
  }

  function fiche(over: Partial<ResolutionSheet> = {}): ResolutionSheet {
    return {
      projectId: PROJET,
      projectTitle: 'Rebut ligne A',
      problemStatement: 'Rebut à 3,2 %',
      saved: true,
      content: { ...emptyContent() },
      settings: {
        defaults: true,
        questions: [
          { code: 'ANA-01', section: 'ANALYZE', topic: null, label: 'Cause testée ?', answerType: 'TEXT' },
          { code: 'ANA-02', section: 'ANALYZE', topic: null, label: 'Preuve ?', answerType: 'TEXT' },
          { code: 'IMP-01', section: 'IMPROVE', topic: null, label: 'Solution retenue ?', answerType: 'TEXT' }
        ],
        failureTypes: [{ code: 'V10', label: 'Dimensional issue' }],
        severities: [{ level: 1, label: 'Sévère' }]
      },
      photos: [],
      updatedAt: '2026-12-01T08:00:00Z',
      ...over
    };
  }

  /**
   * Monte l'écran. Le DOSSIER SE PASSE ICI : l'espion est recréé à chaque
   * montage, de sorte qu'un `returnValue` posé avant l'appel serait perdu — et
   * la lecture des dossiers a lieu PENDANT le montage, donc le poser après
   * n'exercerait pas le chemin qu'on veut éprouver.
   */
  async function setup(
    peutModifier = true,
    lignes: ActionLine[] = [ligne(CAPA)],
    lu: CapaCaseResponse = dossier()
  ): Promise<void> {
    svc = jasmine.createSpyObj<DmaicResolutionService>('DmaicResolutionService',
      ['sheet', 'save', 'uploadPhoto', 'updateRemark', 'deletePhoto', 'claimReport']);
    const avecActions = fiche({
      content: { ...emptyContent(), actions: lignes }
    });
    svc.sheet.and.returnValue(of(avecActions));
    svc.save.and.returnValue(of(avecActions));

    capa = jasmine.createSpyObj<CapaService>('CapaService',
      ['getCase', 'updateAction', 'reopenCase']);
    capa.reopenCase.and.returnValue(of(dossier('PENDING', 'IN_PROGRESS')));
    capa.getCase.and.returnValue(of(lu));
    capa.updateAction.and.returnValue(of(dossier().actions![0]));

    const ishikawa = jasmine.createSpyObj<IshikawaService>('IshikawaService',
      ['listDiagrams', 'createDiagram']);
    ishikawa.listDiagrams.and.returnValue(of({
      content: [], totalElements: 0, totalPages: 0, number: 0, size: 50
    } as unknown as IshikawaPage));
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);
    dialog = jasmine.createSpyObj<MatDialog>('MatDialog', ['open']);
    dialog.open.and.returnValue({
      afterClosed: () => of(undefined)
    } as unknown as MatDialogRef<unknown>);
    const dmaic = jasmine.createSpyObj<DmaicService>('DmaicService', ['createDevice']);
    const authz = jasmine.createSpyObj<AuthzService>('AuthzService', ['can']);
    authz.can.and.returnValue(new BehaviorSubject<boolean>(peutModifier).asObservable());

    await TestBed.configureTestingModule({
      declarations: [DmaicResolutionComponent],
      imports: [SharedModule, UiModule, FormsModule, UserPickerModule, NoopAnimationsModule],
      providers: [
        provideRouter([]),
        provideDirectoryStub(),
        { provide: DmaicResolutionService, useValue: svc },
        { provide: CapaService, useValue: capa },
        { provide: IshikawaService, useValue: ishikawa },
        { provide: DmaicService, useValue: dmaic },
        { provide: AuthzService, useValue: authz },
        { provide: AuthService, useValue: { snapshot: () => ({ userId: 'u-1' }) } },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: snack }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(DmaicResolutionComponent);
    component = fixture.componentInstance;
    component.projectId = PROJET;
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  function voir(phase: DmaicPhase): void {
    component.projectPhase = 'CONTROL';
    component.view = phase;
    fixture.detectChanges();
  }

  /** Le registre des dossiers lus, tel que la fiche le tient. */
  function registre(): Map<string, CapaCaseResponse> {
    return (component as unknown as { capas: Map<string, CapaCaseResponse> }).capas;
  }

  // ---------- le statut se lit ----------

  it('LIT LE DOSSIER de chaque action liée, à la lecture de la fiche', async () => {
    await setup();

    expect(capa.getCase).toHaveBeenCalledWith(CAPA);
    expect(component.statusFromCapa(component.draft.actions[0])).toBeTrue();
  });

  it('une action SANS dossier garde son menu : rien ne le porte à sa place', async () => {
    await setup(true, [ligne(null)]);

    expect(capa.getCase).not.toHaveBeenCalled();
    expect(component.statusFromCapa(component.draft.actions[0])).toBeFalse();
  });

  it('un dossier illisible laisse la ligne à son menu, sans inventer de statut', async () => {
    await setup();
    registre().clear();

    expect(component.statusFromCapa(component.draft.actions[0])).toBeFalse();
  });

  it('TRADUIT LES STATUTS DU DOSSIER dans les codes de la fiche', async () => {
    await setup();
    const traduit = (s: CapaStatus) =>
      (component as unknown as { statusOf(c: CapaCaseResponse): string })
        .statusOf(dossier('PENDING', s));

    expect(traduit('OPEN')).toBe('OPEN');
    expect(traduit('IN_PROGRESS')).toBe('IN_PROGRESS');
    expect(traduit('RESOLVED')).toBe('IN_REVIEW');
    expect(traduit('CLOSED')).toBe('CLOSED');
    // Un dossier refusé ne produira rien : la ligne se lit comme close, et
    // c'est le dossier qu'on ouvre pour en connaître la raison.
    expect(traduit('REJECTED')).toBe('CLOSED');
  });

  /**
   * LIRE LES DOSSIERS NE SALIT PAS LA FICHE.
   *
   * <p>La lecture alignait le brouillon sur ce qu'elle trouvait. La fiche se
   * déclarait alors « modifiée » dès son ouverture, ce qui éteignait le bouton
   * « Rapport client » sous une aide parlant de changements non enregistrés —
   * y compris pour un lecteur sans droit d'enregistrer, qui n'y pouvait rien.
   */
  it("N'OUVRE PAS LA FICHE EN « MODIFIÉE » : lire un dossier n'est pas la changer", async () => {
    // Le dossier dit « en cours » là où la ligne enregistrée dit « ouverte ».
    await setup(true, [ligne(CAPA)], dossier('IN_PROGRESS', 'IN_PROGRESS'));

    expect(component.dirty)
      .withContext('sinon le rapport client est refusé à l’ouverture, sans recours')
      .toBeFalse();
    expect(component.draft.actions[0].status)
      .withContext('le brouillon ne bouge qu’au geste de l’utilisateur')
      .toBe('OPEN');
  });

  it('mais AFFICHE le statut du dossier, et non celui du dernier enregistrement', async () => {
    await setup(true, [ligne(CAPA)], dossier('IN_PROGRESS', 'IN_PROGRESS'));

    expect(component.displayStatus(component.draft.actions[0])).toBe('IN_PROGRESS');
  });

  it('une ligne sans dossier affiche le sien, faute de mieux', async () => {
    await setup(true, [{ ...ligne(null), status: 'IN_REVIEW' }]);

    expect(component.displayStatus(component.draft.actions[0])).toBe('IN_REVIEW');
  });

  it("affiche le statut et DIT D'OÙ IL VIENT, sans quoi on chercherait le menu disparu", async () => {
    await setup();
    voir('IMPROVE');

    expect(un('statut-capa'))
      .withContext('la note « porté par la CAPA » explique le menu absent')
      .not.toBeNull();
  });

  // ---------- les deux gestes ----------

  it('PROPOSE « Démarrer » tant que l’action du dossier n’a pas commencé', async () => {
    await setup();

    expect(component.canStart(component.draft.actions[0])).toBeTrue();
  });

  it('et ne le propose plus une fois commencée', async () => {
    await setup();
    registre().set(CAPA, dossier('IN_PROGRESS', 'IN_PROGRESS'));

    expect(component.canStart(component.draft.actions[0])).toBeFalse();
    expect(component.canComplete(component.draft.actions[0])).toBeTrue();
  });

  it('« Terminer » disparaît quand l’action est faite : il n’y a plus rien à terminer', async () => {
    await setup();
    registre().set(CAPA, dossier('DONE', 'RESOLVED'));

    expect(component.canComplete(component.draft.actions[0])).toBeFalse();
  });

  it('AUCUN GESTE SANS LE DROIT DE MODIFIER : la fiche se lit alors seulement', async () => {
    await setup(false);

    expect(component.canStart(component.draft.actions[0])).toBeFalse();
    expect(component.canComplete(component.draft.actions[0])).toBeFalse();
  });

  it("DÉMARRER ÉCRIT DANS LE DOSSIER, et non sur la ligne : ses règles restent chez lui", async () => {
    await setup();

    component.startAction(component.draft.actions[0]);

    expect(capa.updateAction).toHaveBeenCalledWith(CAPA, 'act-1', { status: 'IN_PROGRESS' });
  });

  it('TERMINER porte le dossier à « faite », puis la ligne à 100 % et à son jour', async () => {
    await setup();
    capa.getCase.and.returnValue(of(dossier('DONE', 'RESOLVED')));

    component.completeAction(component.draft.actions[0]);

    expect(capa.updateAction).toHaveBeenCalledWith(CAPA, 'act-1', { status: 'DONE' });
    // C'est la fiche ENVOYÉE qu'on inspecte : la réponse du serveur écrase le
    // brouillon à la relecture, et le double rend ici une fiche figée. Ce qui
    // compte est ce que le serveur reçoit — le rapport client lira ces deux
    // colonnes, et non le dossier.
    const envoye = svc.save.calls.mostRecent().args[1];
    expect(envoye.actions[0].percent)
      .withContext('le rapport client lit ce pourcentage, pas le dossier')
      .toBe(100);
    expect(envoye.actions[0].doneOn).not.toBeNull();
    expect(envoye.actions[0].status).toBe('IN_REVIEW');
  });

  it("UN ÉCHEC D'ÉCRITURE le dit et ne touche à rien", async () => {
    await setup();
    svc.save.calls.reset();
    capa.updateAction.and.returnValue(throwError(() => ({ status: 409 })));

    component.startAction(component.draft.actions[0]);

    expect(snack.open).toHaveBeenCalled();
    expect(component.draft.actions[0].percent).toBe(0);
    expect(svc.save).not.toHaveBeenCalled();
  });

  it("UNE RELECTURE RATÉE N'INVENTE PAS l'état : le dossier a bougé, la ligne attend", async () => {
    await setup();
    capa.getCase.and.returnValue(throwError(() => ({ status: 503 })));

    component.completeAction(component.draft.actions[0]);

    expect(snack.open).toHaveBeenCalled();
    expect(component.draft.actions[0].percent)
      .withContext('on ne pose pas 100 % sur la foi d’une écriture non relue')
      .toBe(0);
  });

  // ---------- rouvrir ----------

  it('PROPOSE « Rouvrir » APRÈS la clôture : une action terminée trop vite se reprend', async () => {
    await setup(true, [ligne(CAPA)], dossier('DONE', 'CLOSED'));

    expect(component.canReopen(component.draft.actions[0])).toBeTrue();
  });

  it('et le propose aussi sur un dossier résolu, où le verdict n’est pas encore rendu', async () => {
    await setup(true, [ligne(CAPA)], dossier('DONE', 'RESOLVED'));

    expect(component.canReopen(component.draft.actions[0])).toBeTrue();
  });

  it('mais PAS sur un dossier en cours : il n’y a pas eu de clôture à défaire', async () => {
    await setup(true, [ligne(CAPA)], dossier('IN_PROGRESS', 'IN_PROGRESS'));

    expect(component.canReopen(component.draft.actions[0])).toBeFalse();
  });

  it('ni sur un dossier REJETÉ : la décision a été de ne pas traiter', async () => {
    await setup(true, [ligne(CAPA)], dossier('PENDING', 'REJECTED'));

    expect(component.canReopen(component.draft.actions[0])).toBeFalse();
  });

  it('ni sans le droit de modifier : la fiche se lit alors seulement', async () => {
    await setup(false, [ligne(CAPA)], dossier('DONE', 'CLOSED'));

    expect(component.canReopen(component.draft.actions[0])).toBeFalse();
  });

  it('ni sans dossier à qui parler : il n’y a personne à rouvrir', async () => {
    await setup(true, [ligne(null)]);

    expect(component.canReopen(component.draft.actions[0])).toBeFalse();
  });

  it('ROUVRIR ÉCRIT DANS LE DOSSIER, et la ligne REND ses 100 % et sa date', async () => {
    await setup(true, [{
      ...ligne(CAPA), status: 'CLOSED', percent: 100, doneOn: '2026-12-01'
    }], dossier('DONE', 'CLOSED'));
    capa.getCase.and.returnValue(of(dossier('PENDING', 'IN_PROGRESS')));

    component.reopenAction(component.draft.actions[0]);

    expect(capa.reopenCase).toHaveBeenCalledWith(CAPA);
    const envoye = svc.save.calls.mostRecent().args[1];
    expect(envoye.actions[0].status).toBe('IN_PROGRESS');
    expect(envoye.actions[0].percent)
      .withContext('sinon le projet se refermerait seul sur une action à traiter')
      .toBe(0);
    expect(envoye.actions[0].doneOn)
      .withContext('une action qui n’est plus faite n’a pas de date de clôture')
      .toBeNull();
  });

  it('une action rouverte dont l’avancement était saisi sous 100 % le garde', async () => {
    await setup(true, [{
      ...ligne(CAPA), status: 'CLOSED', percent: 60, doneOn: '2026-12-01'
    }], dossier('DONE', 'CLOSED'));
    capa.getCase.and.returnValue(of(dossier('IN_PROGRESS', 'IN_PROGRESS')));

    component.reopenAction(component.draft.actions[0]);

    expect(svc.save.calls.mostRecent().args[1].actions[0].percent)
      .withContext('personne n’a contredit ce 60 %')
      .toBe(60);
  });

  it('UN REFUS DU SERVEUR le dit et ne touche à rien', async () => {
    await setup(true, [{
      ...ligne(CAPA), status: 'CLOSED', percent: 100
    }], dossier('DONE', 'CLOSED'));
    svc.save.calls.reset();
    capa.reopenCase.and.returnValue(throwError(() => ({ status: 409 })));

    component.reopenAction(component.draft.actions[0]);

    expect(snack.open).toHaveBeenCalled();
    expect(component.draft.actions[0].percent).toBe(100);
    expect(svc.save).not.toHaveBeenCalled();
  });

  it('TERMINER reprend la date du dossier, et n’invente la sienne qu’à défaut', async () => {
    await setup();
    const avecJour = dossier('DONE', 'RESOLVED');
    avecJour.actions![0].completedAt = '2026-11-12T16:00:00Z';
    capa.getCase.and.returnValue(of(avecJour));

    component.completeAction(component.draft.actions[0]);

    expect(svc.save.calls.mostRecent().args[1].actions[0].doneOn).toBe('2026-11-12');
  });

  it('un geste en cours ne se redéclenche pas : une action ne part pas deux fois', async () => {
    await setup();
    capa.updateAction.calls.reset();
    (component as unknown as { moving: Set<string> }).moving = new Set([CAPA]);

    component.startAction(component.draft.actions[0]);

    expect(capa.updateAction).not.toHaveBeenCalled();
  });

  // ---------- l'origine du dossier créé depuis la fiche ----------

  it("OUVRE SES DOSSIERS SOUS « Projet DMAIC », et non sous « Détection interne »", async () => {
    await setup();
    voir('IMPROVE');

    component.addAction();

    const data = dialog.open.calls.mostRecent().args[1]?.data as CapaCreateDialogData;
    expect(data.source?.type)
      .withContext("« Détection interne » n'adosse le dossier à aucun registre : il reste orphelin du projet")
      .toBe('DMAIC_PROJECT');
    expect(data.source?.reference).toBe('Rebut ligne A');
  });

  // ---------- ce qui manque, dans toutes les phases ----------

  it('COMPTE LES CHAMPS NON RENSEIGNÉS DE LA PHASE REGARDÉE, sans attendre un refus', async () => {
    await setup();
    voir('ANALYZE');

    expect(component.pendingInView)
      .withContext('on apprenait ce qui bloquait en se faisant refuser le passage')
      .toBeGreaterThan(0);
  });

  it('et le compte tombe à mesure qu’on répond', async () => {
    await setup();
    voir('ANALYZE');
    const avant = component.pendingInView;

    component.setAnswer('ANA-01', 'Jeu du guide');

    expect(component.pendingInView).toBe(avant - 1);
  });

  it('marque la question elle-même, pour qu’on la trouve sans la chercher', async () => {
    await setup();
    voir('ANALYZE');
    const question = {
      code: 'ANA-01', section: 'ANALYZE' as const, topic: null,
      label: 'Cause testée ?', answerType: 'TEXT' as const
    };

    expect(component.pending(question)).toBeTrue();

    component.setAnswer('ANA-01', 'Jeu du guide');

    expect(component.pending(question)).toBeFalse();
  });

  it('signale aussi la synthèse EXIGÉE restée vide, et se tait sur celle qui ne l’est pas', async () => {
    await setup();

    expect(component.pendingSummary('ANALYZE')).toBeTrue();
    expect(component.pendingSummary('MEASURE'))
      .withContext('la phase Mesurer se tient par ses relevés')
      .toBeFalse();
    expect(component.pendingSummary('DEFINE'))
      .withContext('« Définir » ne porte aucune synthèse')
      .toBeFalse();
  });

  it("une action de confinement TIENT le confinement : sa synthèse n'est plus attendue", async () => {
    await setup(true, [{ ...ligne(null), containment: true }]);

    expect(component.pendingSummary('CONTAIN')).toBeFalse();
  });

  // ---------- la cause racine, sous les cinq pourquoi ----------

  it('POSE LE CADRE DE LA CAUSE RACINE sous les cinq pourquoi, où la chaîne aboutit', async () => {
    await setup();
    voir('ANALYZE');

    expect(un('cause-racine'))
      .withContext("la conclusion d'une chaîne de pourquoi s'écrit au bout de la chaîne")
      .not.toBeNull();
  });
});
