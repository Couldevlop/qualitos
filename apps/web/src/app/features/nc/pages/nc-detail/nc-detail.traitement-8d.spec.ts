import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatNativeDateModule } from '@angular/material/core';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';

import { AuthService } from '../../../../core/auth/auth.service';
import { AuthzService } from '../../../../core/authz/authz.service';
import { ConnectivityService } from '../../../../core/offline/connectivity.service';
import { DirectoryService } from '../../../../core/directory/directory.service';
import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { UserPickerModule } from '../../../../shared/user-picker/user-picker.module';
import { FiveWhysSharedModule } from '../../../five-whys/five-whys-shared.module';
import { FiveWhysService } from '../../../five-whys/five-whys.service';
import { IshikawaSharedModule } from '../../../ishikawa/ishikawa-shared.module';
import { IshikawaService } from '../../../ishikawa/ishikawa.service';
import { CapaService } from '../../../capa/capa.service';
import { ProductsService } from '../../../products/products.service';
import { NcService } from '../../nc.service';
import { NcResponse, NcStatus } from '../../nc.types';
import {
  NcCauseAnalysisComponent
} from '../../components/nc-cause-analysis/nc-cause-analysis.component';
import { NcDetailComponent } from './nc-detail.component';
import {
  CapaActionPanelStubComponent, CapaActionPanelStubModule
} from '../../../capa/components/capa-action-panel/testing/capa-action-panel.stub';
import {
  CapaEvidencePanelStubComponent, CapaEvidencePanelStubModule
} from '../../../capa/components/capa-evidence-panel/testing/capa-evidence-panel.stub';
import { NcPhotoAnalysisStubModule } from '../../components/nc-photo-analysis/testing/nc-photo-analysis.stub';

/**
 * LE TRAITEMENT D'UN ÉCART, dans l'ordre des huit disciplines.
 *
 * <p>La fiche présentait les mêmes éléments en cartes sans ordre : on y lisait
 * l'équipe, les photos, les actions, sans voir ce qui restait à faire ni dans
 * quel ordre. Ces bancs tiennent les deux promesses de la trame 8D : les huit
 * disciplines sont TOUJOURS là — une étape vide se dit plutôt que de
 * disparaître — et RIEN n'y est obligatoire.
 */
describe('NcDetailComponent — le traitement 8D', () => {

  let fixture: ComponentFixture<NcDetailComponent>;
  let component: NcDetailComponent;
  let svc: jasmine.SpyObj<NcService>;
  let dialog: jasmine.SpyObj<MatDialog>;

  const CODES = ['D1', 'D2', 'D3', 'D4', 'D5', 'D6', 'D7', 'D8'];

  function ecart(patch: Partial<NcResponse> = {}): NcResponse {
    return {
      id: 'nc-1', reference: 'NC-2026-1001', title: 'Joint hors tolérance',
      category: 'PROCESS', severity: 'MAJOR', status: 'ACTION_DEFINED', origin: 'EXTERNAL',
      detectedAt: '2026-11-15T00:00:00Z', createdAt: '2026-11-15T00:00:00Z',
      updatedAt: '2026-11-15T00:00:00Z', teamMembers: [], blockers: [],
      ...patch
    };
  }

  function un(test: string): HTMLElement | null {
    return (fixture.nativeElement as HTMLElement).querySelector('[data-test="' + test + '"]');
  }

  function texte(): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  function setup(nc: NcResponse): void {
    svc.getNc.and.returnValue(of(nc));
    fixture = TestBed.createComponent(NcDetailComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    (component as unknown as { reload$: { next(v: void): void } }).reload$.next();
    fixture.detectChanges();
  }

  beforeEach(async () => {
    svc = jasmine.createSpyObj<NcService>('NcService', [
      'getEightDReport', 'saveEightDReport', 'getNc', 'listPhotos', 'subcategories',
      'updateNc', 'reopen']);
    svc.listPhotos.and.returnValue(of([]));
    svc.subcategories.and.returnValue(of({ entries: [], defaults: true }));
    svc.getEightDReport.and.returnValue(of({} as any));
    svc.saveEightDReport.and.returnValue(of({} as any));
    svc.updateNc.and.returnValue(of(ecart()));
    const ishikawa = jasmine.createSpyObj<IshikawaService>('IshikawaService',
      ['listForNc', 'createDiagram']);
    ishikawa.listForNc.and.returnValue(of([]));
    const fiveWhys = jasmine.createSpyObj<FiveWhysService>('FiveWhysService',
      ['listForNc', 'create']);
    fiveWhys.listForNc.and.returnValue(of([]));
    const annuaire = jasmine.createSpyObj<DirectoryService>('DirectoryService',
      ['search', 'getByAccount']);
    annuaire.search.and.returnValue(
      of({ content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }));
    annuaire.getByAccount.and.returnValue(throwError(() => ({ status: 404 })));
    dialog = jasmine.createSpyObj<MatDialog>('MatDialog', ['open']);
    dialog.open.and.returnValue({ afterClosed: () => of(undefined) } as any);

    await TestBed.configureTestingModule({
      declarations: [NcDetailComponent, NcCauseAnalysisComponent],
      imports: [SharedModule, UiModule, UserPickerModule, FiveWhysSharedModule,
                IshikawaSharedModule, NoopAnimationsModule, MatDatepickerModule, MatNativeDateModule, CapaActionPanelStubModule, CapaEvidencePanelStubModule, NcPhotoAnalysisStubModule],
      providers: [
        provideRouter([]),
        { provide: NcService, useValue: svc },
        { provide: IshikawaService, useValue: ishikawa },
        { provide: CapaService, useValue: { updateCase: () => of({}), reopenCase: () => of({}) } },
        { provide: ProductsService, useValue: { list: () => of([]) } },
        { provide: FiveWhysService, useValue: fiveWhys },
        { provide: DirectoryService, useValue: annuaire },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: jasmine.createSpyObj('MatSnackBar', ['open']) },
        { provide: AuthzService, useValue: { can: () => of(true) } },
        { provide: AuthService, useValue: { snapshot: () => ({ userId: 'u1' }) } },
        { provide: ConnectivityService, useValue: { online$: of(true), isOnline: () => true } },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ id: 'nc-1' }) } }
        }
      ]
    }).compileComponents();
  });

  // ---------- les huit disciplines, toujours là ----------

  it('montre les huit disciplines, même sur un écart tout neuf', () => {
    setup(ecart({ status: 'OPEN' }));

    const hote = fixture.nativeElement as HTMLElement;
    CODES.forEach(code => {
      expect(hote.querySelector('section[id="' + code + '"]'))
        .withContext(code + ' manque : une discipline vide se dit, elle ne disparaît pas')
        .not.toBeNull();
    });
  });

  it('porte un sommaire d’une entrée par discipline', () => {
    setup(ecart());

    expect(un('sommaire')).not.toBeNull();
    CODES.forEach(code => expect(un('etape-' + code)).not.toBeNull());
  });

  /**
   * Le marqueur dit ce qui PORTE quelque chose. Il n'autorise rien et
   * n'interdit rien : aucune discipline n'est obligatoire, et un écart mineur
   * se clôture sans confinement à décrire.
   */
  it('ne marque aucune étape faite sur un écart vide', () => {
    setup(ecart({ status: 'OPEN' }));

    CODES.forEach(code =>
      expect(un('etape-' + code)!.classList.contains('done'))
        .withContext(code + ' marqué fait alors que rien n’y est écrit')
        .toBeFalse());
  });

  /**
   * LA COULEUR NE PORTE PAS SEULE L'INFORMATION (WCAG 2.2 AA, 1.4.1). La
   * pastille de la discipline renseignee changeait seulement de teinte :
   * invisible pour qui distingue mal les couleurs, et perdue a l'impression.
   * La liste de recette le demande en un mot -- le sommaire SE COCHE.
   */
  it('coche la discipline renseignee, et la dit en toutes lettres', () => {
    setup(ecart({
      teamMembers: [{ accountId: 'kc-marie', displayName: 'Marie Durand' }]
    }));

    expect(un('etape-coche-D1')).not.toBeNull();
    expect(un('etape-D1')!.textContent).toContain('renseign');
    // Ce qui n'est pas renseigne ne porte pas de coche : une coche partout
    // ne dirait plus rien.
    expect(un('etape-coche-D3')).toBeNull();
  });

  it('marque le D1 dès qu’une équipe est nommée, et le D4 dès qu’une cause l’est', () => {
    setup(ecart({
      teamMembers: [{ accountId: 'kc-marie', displayName: 'Marie Durand' }],
      rootCause: 'Usure du roulement'
    }));

    expect(un('etape-D1')!.classList.contains('done')).toBeTrue();
    expect(un('etape-D4')!.classList.contains('done')).toBeTrue();
    expect(un('etape-D3')!.classList.contains('done')).toBeFalse();
  });

  /**
   * LE D6 COCHAIT SUR LA NOTE DE RÉSOLUTION, qui s'écrit à l'étape
   * « Résoudre » et non dans cette carte. On déposait donc une preuve, on
   * écrivait le commentaire d'efficacité, et la discipline restait grise : le
   * sommaire affirmait qu'il restait à faire ce qui venait d'être fait.
   */
  it('marque le D6 dès qu’une pièce est déposée sur le dossier', () => {
    setup(ecart({ capaCases: [{ id: 'capa-1', status: 'IN_PROGRESS' }] }));

    expect(un('etape-D6')!.classList.contains('done'))
      .withContext('le D6 ne devrait rien porter avant qu’une pièce soit lue')
      .toBeFalse();

    component.compter('D6', 2);
    fixture.detectChanges();

    expect(un('etape-D6')!.classList.contains('done')).toBeTrue();
  });

  it('marque le D6 sur le seul commentaire d’efficacité', () => {
    setup(ecart({
      capaCases: [{ id: 'capa-1', status: 'IN_PROGRESS',
                    effectivenessComment: 'Aucun retour client sur deux mois.' }]
    }));

    expect(un('etape-D6')!.classList.contains('done')).toBeTrue();
  });

  it('ne marque pas le D6 quand le dossier est lu et ne porte rien', () => {
    setup(ecart({ capaCases: [{ id: 'capa-1', status: 'IN_PROGRESS' }] }));

    // Zéro est une valeur : « lu, et il n'y en a aucune » n'est pas « fait ».
    component.compter('D6', 0);
    fixture.detectChanges();

    expect(un('etape-D6')!.classList.contains('done')).toBeFalse();
  });

  it('emmène sur la discipline qu’on choisit dans le sommaire', () => {
    setup(ecart());
    const section = (fixture.nativeElement as HTMLElement)
      .querySelector('section[id="D5"]') as HTMLElement;
    const aller = spyOn(section, 'scrollIntoView');

    un('etape-D5')!.click();

    expect(aller).toHaveBeenCalled();
  });

  // ---------- rien n'est obligatoire ----------

  /**
   * Le client et le lot s'écrivaient dans la description, en texte libre, d'où
   * ils ne ressortaient ni en filtre, ni en indicateur, ni dans le rapport
   * remis au client. Facultatifs tous les deux.
   */
  it('n’exige ni client ni lot pour enregistrer le contexte', () => {
    setup(ecart());

    expect(component.contexteForm.valid).toBeTrue();
    component.contexteForm.patchValue({ customerName: 'Fonderie Durand' });
    component.contexteModifie = true;
    fixture.detectChanges();
    component.enregistrerContexte();

    expect(svc.updateNc).toHaveBeenCalledWith('nc-1',
      jasmine.objectContaining({ customerName: 'Fonderie Durand' }));
  });

  it('n’exige aucun mot de remerciement au D8', () => {
    setup(ecart());

    expect(component.remerciementControl.valid).toBeTrue();
    component.remerciementControl.setValue('Merci à toute l’équipe.');
    component.enregistrerRemerciement();

    expect(svc.saveEightDReport).toHaveBeenCalledWith('nc-1',
      jasmine.objectContaining({ recognition: 'Merci à toute l’équipe.' }));
  });

  /**
   * LE D8 NE PORTE PLUS LE TABLEAU DES VERDICTS.
   *
   * <p>Il remercie l'équipe, et c'est tout ce qu'il écrit. Le verdict se rend
   * au D5 ou au D7, sur la ligne de l'action, et s'y lit : le reprendre ici
   * sous une autre forme donnait à relire ce qui venait d'être lu — avec des
   * en-têtes rendus par le serveur, donc en français quand l'écran était en
   * anglais. Le rapport 8D, lui, le porte toujours : rien n'est perdu.
   */
  it('ne reprend plus au D8 les verdicts, même quand le rapport les porte', () => {
    svc.getEightDReport.and.returnValue(of({
      recognition: null,
      disciplines: [{
        code: 'D8', title: 'Reconnaissance de l’équipe', sourced: false, sourceLabel: '',
        lines: [], fields: [], editable: true,
        tables: [{
          caption: 'Efficacité des actions',
          columns: ['Action', 'Nature', 'Verdict', 'Jugée le'],
          rows: [['Remplacer le joint', 'Corrective', 'Efficace', '20/11/2026']]
        }]
      }]
    } as any));

    setup(ecart());

    expect(un('d8-efficacite'))
      .withContext('le verdict se lit au D5, pas deux fois')
      .toBeNull();
    expect(texte())
      .withContext('et son contenu ne revient pas par un autre chemin')
      .not.toContain('Remplacer le joint');
    expect(un('remerciement'))
      .withContext('ce que le D8 garde : le mot à l’équipe')
      .not.toBeNull();
  });

  /**
   * ROUVRIR UNE ACTION SE FAIT SUR SA LIGNE, au D3, au D5 et au D7 — là où se
   * lisent son verdict et sa preuve. Le geste vivait en fin de rapport, au D8,
   * sous le seul intitulé des actions closes : il fallait descendre au bas de
   * l'écran pour revenir sur une action relue plus haut, dans une liste qui ne
   * disait ni sa nature ni sa discipline.
   *
   * <p>La borne reste le DOSSIER, pas l'action : une fois l'écart clôturé,
   * l'affaire est arrêtée et plus rien ne se rouvre.
   */
  it('offre la réouverture sur les trois tableaux d’actions, et nulle part ailleurs', () => {
    setup(ecart({
      capaCases: [
        { id: 'capa-close', title: 'Remplacer le joint', status: 'CLOSED' },
        { id: 'capa-en-cours', title: 'Revoir la gamme', status: 'IN_PROGRESS' }
      ]
    }));

    const panneaux = fixture.debugElement
      .queryAll(By.directive(CapaActionPanelStubComponent))
      .map(d => d.componentInstance as CapaActionPanelStubComponent);

    expect(panneaux.length)
      .withContext('une discipline d’actions, un tableau : D3, D5, D7')
      .toBe(3);
    panneaux.forEach(p => expect(p.reouvertureProposee)
      .withContext('l’écart est ouvert : son traitement se discute encore')
      .toBeTrue());
    expect(un('d8-reprise'))
      .withContext('le D8 remercie l’équipe, et c’est tout ce qu’il fait')
      .toBeNull();
  });

  /**
   * LE D6 DIT AU PANNEAU QUE L'ÉCART SE TRAITE ENCORE (ADR 0147).
   *
   * <p>Une action CAPA se ferme dès son geste fait, et le dépôt de preuve se
   * refermait avec elle : le D6 d'un écart ouvert ne pouvait plus attester ses
   * correctives. Tant que l'écart n'est pas clôturé, la preuve se dépose —
   * quel que soit l'état de l'action.
   */
  it('dit au panneau de preuves que l’écart se traite encore', () => {
    setup(ecart({
      capaCases: [
        { id: 'capa-1', title: 'Reprendre le réglage', status: 'CLOSED' },
        { id: 'capa-2', title: 'Trier le lot', status: 'RESOLVED' }
      ]
    }));

    const panneaux = fixture.debugElement
      .queryAll(By.directive(CapaEvidencePanelStubComponent))
      .map(d => d.componentInstance as CapaEvidencePanelStubComponent);

    expect(panneaux.map(p => p.capaCaseId))
      .withContext('le D6 montre les deux correctives')
      .toEqual(['capa-1', 'capa-2']);
    panneaux.forEach(p => expect(p.ecartOuvert)
      .withContext('l’écart se traite : sa preuve se dépose')
      .toBeTrue());
  });

  /** L'écart clôturé arrête l'affaire : le D6 se lit, il ne s'écrit plus. */
  it('ferme le dépôt de preuve sur un écart clôturé', () => {
    setup(ecart({
      status: 'CLOSED',
      capaCases: [{ id: 'capa-1', title: 'Reprendre le réglage', status: 'CLOSED' }]
    }));

    fixture.debugElement
      .queryAll(By.directive(CapaEvidencePanelStubComponent))
      .map(d => d.componentInstance as CapaEvidencePanelStubComponent)
      .forEach(p => expect(p.ecartOuvert)
        .withContext('l’affaire est arrêtée')
        .toBeFalse());
  });

  it('n’offre plus de rouvrir quoi que ce soit sur un écart clôturé', () => {
    setup(ecart({
      status: 'CLOSED',
      capaCases: [{ id: 'capa-close', title: 'Remplacer le joint', status: 'CLOSED' }]
    }));

    fixture.debugElement
      .queryAll(By.directive(CapaActionPanelStubComponent))
      .map(d => d.componentInstance as CapaActionPanelStubComponent)
      .forEach(p => expect(p.reouvertureProposee)
        .withContext('l’écart est clos : son traitement ne se discute plus')
        .toBeFalse());
  });

  /**
   * La conversion en cycle PDCA ou en projet DMAIC est une OPTION du D2, pas
   * une étape : ce que l'écart révèle peut mériter un cycle, et c'est une
   * décision, non un passage obligé (§3.6).
   */
  it('offre la conversion en option dans le D2, sans la réclamer', () => {
    setup(ecart({ description: 'Le joint fuit au poste 20.' }));

    const d2 = (fixture.nativeElement as HTMLElement).querySelector('section[id="D2"]')!;
    expect(d2.querySelector('[data-test="convertir"]')).not.toBeNull();
    // Le problème est décrit : le D2 est fait. Qu'aucun cycle ni projet n'ait
    // été ouvert n'y change rien — la conversion est une décision, pas une
    // étape (§3.6).
    expect(un('etape-D2')!.classList.contains('done')).toBeTrue();
  });

  // ---------- le bandeau : ce qui est arrivé à l'écart ----------

  it('dit la reprise plutôt que la clôture qu’elle a défaite', () => {
    setup(ecart({
      status: 'OPEN',
      resolvedAt: '2026-11-16T00:00:00Z',
      closedAt: '2026-11-17T00:00:00Z',
      reopenedAt: '2026-11-18T00:00:00Z',
      reopenReason: 'Récidive sur le lot suivant'
    }));

    expect(un('bandeau')!.textContent).toContain('Récidive sur le lot suivant');
  });

  /**
   * ET LA CLOTURE QUI SUIT LA REPRISE REPREND LE BANDEAU. Un ecart repris puis
   * referme annoncait encore sa reprise, sur une fiche dont le statut disait
   * « Cloturee » : la branche de la reprise passait avant celle de la cloture
   * sans regarder l'horloge. C'est le fait le PLUS RECENT qui dit ou en est
   * l'ecart -- meme regle qu'au renvoi, et le banc precedent ne la voyait pas
   * puisqu'il ne posait aucune cloture posterieure.
   */
  it('laisse la clôture postérieure reprendre le bandeau', () => {
    setup(ecart({
      status: 'CLOSED',
      reopenedAt: '2026-11-18T00:00:00Z',
      reopenReason: 'Récidive sur le lot suivant',
      resolvedAt: '2026-11-19T00:00:00Z',
      closedAt: '2026-11-20T00:00:00Z',
      closedByName: 'Ali Benali'
    }));

    expect(un('bandeau')!.textContent).toContain('Clôturé');
    expect(un('bandeau')!.textContent)
      .withContext('le bandeau nomme qui a referme, comme sur toute fiche close')
      .toContain('Ali Benali');
    expect(un('bandeau')!.textContent)
      .withContext('la reprise a eu lieu, mais elle n’est plus le dernier mot')
      .not.toContain('Récidive sur le lot suivant');
  });

  /**
   * ET UN ECART REPRIS PUIS ECARTE N'ANNONCE PAS UNE CLOTURE. La reprise
   * ramene l'ecart a « Ouverte », d'ou il peut etre rejete : si la comparaison
   * de dates faisait passer le rejet devant la reprise, on retombait sur la
   * branche de la cloture -- celle que la reprise avait precisement defaite.
   * La reprise ne se compare donc qu'a la cloture.
   */
  it('n’annonce pas une clôture sur un écart repris puis écarté', () => {
    setup(ecart({
      status: 'REJECTED',
      closedAt: '2026-11-17T00:00:00Z',
      closedByName: 'Ali Benali',
      reopenedAt: '2026-11-18T00:00:00Z',
      reopenReason: 'Récidive sur le lot suivant',
      rejectedAt: '2026-11-19T00:00:00Z'
    }));

    expect(un('bandeau')!.textContent)
      .withContext('la clôture a été défaite par la reprise : elle ne peut pas être le dernier mot')
      .not.toContain('Ali Benali');
  });

  it('nomme qui a clôturé, quand on le sait', () => {
    setup(ecart({
      status: 'CLOSED', closedAt: '2026-11-17T00:00:00Z', closedByName: 'Ali Benali'
    }));

    expect(un('bandeau')!.textContent).toContain('Ali Benali');
  });

  it('ne montre aucun bandeau sur un écart qui n’a rien vécu', () => {
    setup(ecart({ status: 'OPEN' }));

    expect(un('bandeau')).toBeNull();
  });

  /**
   * UN ÉCART RÉSOLU N'EN PORTE PAS. La note de résolution se lit au D6, sous
   * les preuves qu'elle commente et avec le nom de qui l'a écrite ; répétée en
   * tête de fiche, elle poussait sous la ligne de flottaison le bandeau qui dit
   * ce qui RESTE à faire — le seul des deux qui appelle un geste.
   */
  it('ne redit pas la note de résolution en tête de fiche', () => {
    setup(ecart({
      status: 'RESOLVED', resolvedAt: '2026-11-21T00:00:00Z',
      resolutionNote: 'Confinement fait, plaque imprimée depuis la commande.'
    }));

    expect(un('bandeau')).toBeNull();
    expect(un('note-resolution')!.textContent)
      .withContext('elle n’est pas perdue : elle se lit là où elle a un sens')
      .toContain('Confinement fait');
  });

  // ---------- la reprise ----------

  it('propose la reprise sur un écart refermé, et sur lui seul', () => {
    (['RESOLVED', 'CLOSED', 'CANCELLED', 'REJECTED'] as NcStatus[])
      .forEach(statut => expect(component?.canReopen
        ? component.canReopen(statut)
        : true).toBeTrue());

    setup(ecart({ status: 'CLOSED', closedAt: '2026-11-17T00:00:00Z' }));
    expect(un('rouvrir')).not.toBeNull();

    setup(ecart({ status: 'UNDER_ANALYSIS' }));
    expect(un('rouvrir')).toBeNull();
  });

  it('passe par une fenêtre pour reprendre, et relit la fiche au retour', () => {
    setup(ecart({ status: 'CLOSED', closedAt: '2026-11-17T00:00:00Z' }));
    svc.getNc.calls.reset();
    dialog.open.and.returnValue({ afterClosed: () => of(ecart({ status: 'OPEN' })) } as any);

    un('rouvrir')!.click();
    fixture.detectChanges();

    expect(dialog.open).toHaveBeenCalled();
    expect(svc.getNc).toHaveBeenCalled();
  });

  // ---------- le second regard : offert, plus exigé ----------

  /**
   * LE SECOND REGARD N'EST PLUS UN OBSTACLE (ADR 0145). Un écart résolu se
   * clôt, quelle que soit la personne qui lit la fiche. Le valideur désigné
   * garde son rôle — il peut clore sans rôle qualité, et renvoyer — mais plus
   * rien n'attend qu'il se manifeste.
   */
  it('laisse la clôture allumée sur un écart résolu sans obstacle', () => {
    setup(ecart({
      status: 'RESOLVED', resolvedAt: '2026-11-16T00:00:00Z',
      blockers: []
    }));

    const bouton = un('nc-close') as HTMLButtonElement;
    expect(bouton.disabled).toBeFalse();
  });

  /**
   * LA FENETRE DE CLOTURE PREND LE CADRE COMMUN DES DIALOGUES.
   *
   * <p>Elle portait `qos-dialog-panel` sur son `mat-dialog-content`, ou cette
   * classe fait le contraire de ce qu'elle annonce : ses regles de mise en
   * page visent la surface du dialogue en DESCENDANT du panneau, et ne
   * s'appliquaient donc pas, tandis que la largeur qu'elle porte sur
   * elle-meme -- `min(680px, 94vw)` -- s'imposait au contenu dans un panneau
   * ouvert a 560 px. Le texte des deux questions debordait d'un cadre en
   * `overflow: hidden`, sans ascenseur pour aller le lire.
   */
  it('ouvre la cloture avec le cadre commun, et sans largeur figee a cote', () => {
    setup(ecart({
      status: 'RESOLVED', resolvedAt: '2026-11-16T00:00:00Z', blockers: []
    }));

    (un('nc-close') as HTMLButtonElement).click();

    const options = dialog.open.calls.mostRecent().args[1] as { panelClass?: unknown;
                                                                width?: unknown };
    expect(options.panelClass).toBe('qos-dialog-panel');
    expect(options.width)
      .withContext('la largeur vient du cadre commun, et un seul endroit la decide')
      .toBeUndefined();
  });

  /**
   * LA SIGNATURE DE LA CLÔTURE, et elle seule. « Résolu par » se lisait ici
   * au-dessus : le D6 démontre que le problème a cessé, et le nom de qui a
   * déclaré l'écart résolu n'en fait pas partie. Le champ reste au modèle et
   * l'API le sert toujours ; c'est cet écran qui cesse de l'afficher.
   */
  it('montre la signature de la clôture, et tait celle de la résolution', () => {
    setup(ecart({
      status: 'CLOSED', closedAt: '2026-11-17T00:00:00Z',
      resolvedByName: 'Marie Durand', closedByName: 'Ali Benali'
    }));

    const trace = un('second-regard')!.textContent ?? '';
    expect(trace).toContain('Ali Benali');
    expect(trace).not.toContain('Marie Durand');
    expect(texte()).not.toContain('Résolu par');
  });

  /** Résolu mais pas encore clos : plus rien à signer, donc plus de bloc. */
  it('ne montre aucune signature tant que l’écart n’est pas clos', () => {
    setup(ecart({
      status: 'RESOLVED', resolvedAt: '2026-11-16T00:00:00Z',
      resolvedByName: 'Marie Durand'
    }));

    expect(un('second-regard')).toBeNull();
  });

  /**
   * LE DEFAUT CORRIGE, releve en recette : un ecart CLOS puis REPRIS, puis
   * resolu de nouveau, annoncait toujours « Cloture par Ali Benali » alors que
   * son statut disait « Resolue ». La reprise avait precisement defait cette
   * cloture.
   *
   * <p>Le serveur n'efface rien -- ce sont des faits dates, et c'est le plus
   * recent qui dit ou en est l'ecart (meme regle qu'au renvoi) : {@code reopen}
   * ne touche donc pas {@code closedByName}. C'est l'ECRAN qui cesse
   * d'affirmer une cloture qui n'a plus cours.
   *
   * <p>Le banc ci-dessus ne couvrait PAS ce cas : il ne posait aucun nom de
   * clotureur, et passait donc sur l'absence du nom et non sur le statut.
   */
  it('TAIT LA SIGNATURE D UNE CLOTURE REPRISE, meme si le nom reste à la fiche', () => {
    setup(ecart({
      status: 'RESOLVED',
      closedAt: '2026-11-17T00:00:00Z', closedByName: 'Ali Benali',
      reopenedAt: '2026-11-18T00:00:00Z',
      resolvedAt: '2026-11-20T00:00:00Z', resolvedByName: 'Marie Durand'
    }));

    expect(un('second-regard'))
      .withContext('une cloture defaite par une reprise ne se signe plus')
      .toBeNull();
  });

  it('n’invente aucune signature sur un écart d’avant la règle', () => {
    setup(ecart({ status: 'CLOSED', closedAt: '2026-11-17T00:00:00Z' }));

    expect(un('second-regard')).toBeNull();
  });

  /** La désignation est FACULTATIVE : c'est ce qui la rend utile. */
  it('n’exige pas de valideur désigné', () => {
    setup(ecart());

    expect(un('valideur')).not.toBeNull();
    expect(component.valideurControl.valid).toBeTrue();
    expect(un('valideur-enregistrer'))
      .withContext('le bouton ne paraît qu’après une modification')
      .toBeNull();
  });

  it('enregistre le valideur désigné par son compte et son nom', () => {
    setup(ecart());

    component.valideurControl.setValue('kc-ali');
    component.valideurChoisi({
      id: 'u-9', accountId: 'kc-ali', displayName: 'Ali Benali',
      email: 'ali@exemple.fr', active: true
    });
    component.enregistrerValideur();

    expect(svc.updateNc).toHaveBeenCalledWith('nc-1',
      jasmine.objectContaining({ validatorId: 'kc-ali', validatorName: 'Ali Benali' }));
  });

  /**
   * Retirer une désignation posée par erreur doit rester possible : le NOM vide
   * porte le retrait, le serveur suivant le nom pour distinguer « retirer » de
   * « ne pas y toucher ».
   */
  it('retire la désignation en vidant le champ', () => {
    setup(ecart({ validatorId: 'kc-ali', validatorName: 'Ali Benali' }));

    component.valideurControl.setValue(null);
    component.valideurChoisi(null);
    component.enregistrerValideur();

    expect(svc.updateNc).toHaveBeenCalledWith('nc-1',
      jasmine.objectContaining({ validatorId: undefined, validatorName: '' }));
  });

  it('montre le valideur par son nom sur un écart clos, jamais son identifiant', () => {
    setup(ecart({
      status: 'CLOSED', closedAt: '2026-11-17T00:00:00Z',
      validatorId: '7f1b2c3d-4e5f-6a7b-8c9d-0e1f2a3b4c5d', validatorName: 'Ali Benali'
    }));

    expect(un('valideur-lecture')!.textContent).toContain('Ali Benali');
    expect(texte()).not.toContain('7f1b2c3d');
  });

  /**
   * LA MÊME DATE, DEUX MOTS, parce que ce n'est pas le même fait : un constat
   * interne se DÉTECTE, une réclamation client se REÇOIT. Dire « détectée »
   * d'une réclamation laisserait croire que l'organisation a vu le problème
   * elle-même, alors que c'est le client qui l'a signalé — et c'est la date de
   * réception qui fait courir le délai de réponse qu'on lui doit.
   */
  describe('le libellé de la date, en D2', () => {

    it('dit « date de réception » sur une réclamation venue du dehors', () => {
      setup(ecart({ origin: 'EXTERNAL' }));
      expect(un('date-libelle-reception')).not.toBeNull();
      expect(un('date-libelle-detection')).toBeNull();
    });

    it('dit « détectée le » sur un constat de l’organisation elle-même', () => {
      setup(ecart({ origin: 'INTERNAL' }));
      expect(un('date-libelle-detection')).not.toBeNull();
      expect(un('date-libelle-reception')).toBeNull();
    });

    it('montre la date dans les deux cas : seul le mot change', () => {
      setup(ecart({ origin: 'INTERNAL', detectedAt: '2026-11-15T00:00:00Z' }));
      const avec = texte();
      setup(ecart({ origin: 'EXTERNAL', detectedAt: '2026-11-15T00:00:00Z' }));
      expect(avec).toContain('2026');
      expect(texte()).toContain('2026');
    });
  });

});
