import { HttpHeaders, HttpResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatDialog, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar, MatSnackBarRef, TextOnlySnackBar } from '@angular/material/snack-bar';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ActivatedRoute, convertToParamMap, Router } from '@angular/router';
import { of, Subject, throwError } from 'rxjs';

import { AuthService } from '../../../../core/auth/auth.service';
import { SharedModule } from '../../../../shared/shared.module';
import { UiModule } from '../../../../shared/ui/ui.module';
import { NcService } from '../../nc.service';
import { EightDDiscipline, EightDReport, NcResponse } from '../../nc.types';
import { By } from '@angular/platform-browser';

import {
  CapaActionPanelStubComponent, CapaActionPanelStubModule
} from '../../../capa/components/capa-action-panel/testing/capa-action-panel.stub';
import {
  CapaEvidencePanelStubComponent, CapaEvidencePanelStubModule
} from '../../../capa/components/capa-evidence-panel/testing/capa-evidence-panel.stub';
import { FiveWhysService } from '../../../five-whys/five-whys.service';
import { FiveWhysAnalysis } from '../../../five-whys/five-whys.types';
import { IshikawaService } from '../../../ishikawa/ishikawa.service';
import { IshikawaDiagramResponse } from '../../../ishikawa/ishikawa.types';
import {
  NcCauseAnalysisStubComponent, NcCauseAnalysisStubModule
} from '../../components/nc-cause-analysis/testing/nc-cause-analysis.stub';
import { NcEightDComponent } from './nc-eightd.component';

/**
 * L'écran du rapport 8D.
 *
 * <p>Ce qui est vérifié en priorité : une discipline sans source est AFFICHÉE comme
 * telle, le « partiel » se voit, et les gestes d'écriture n'apparaissent que pour qui
 * y a droit — miroir du partage des rôles posé côté serveur.
 */
describe('NcEightDComponent', () => {

  let svc: jasmine.SpyObj<NcService>;
  /** Les retours demandés à la montée de palier, dans l'ordre. */
  let montees: string[];
  /** L'environnement sait-il monter le palier (non en mode hors OIDC). */
  let monteePossible: boolean;
  let router: jasmine.SpyObj<Router>;
  let dialog: jasmine.SpyObj<MatDialog>;
  let snack: jasmine.SpyObj<MatSnackBar>;
  let fixture: ComponentFixture<NcEightDComponent>;
  let component: NcEightDComponent;
  let fiveWhys: jasmine.SpyObj<FiveWhysService>;
  let ishikawa: jasmine.SpyObj<IshikawaService>;

  const NC_ID = 'nc-1';

  function discipline(code: string, servi: boolean, saisie: boolean): EightDDiscipline {
    return {
      code,
      title: 'Discipline ' + code,
      sourced: servi,
      // SERVIE, ELLE SE TAIT SUR SA PROVENANCE : le libellé ne dit plus que ce
      // qui manque, et la discipline vide est la seule à en porter un.
      sourceLabel: servi ? '' : "Aucune source — rien à agréger",
      lines: servi ? ['une ligne de contenu'] : [],
      tables: [],
      fields: [],
      editable: saisie
    };
  }

  function rapport(partiel: Partial<EightDReport> = {}): EightDReport {
    return {
      ncId: NC_ID,
      ncReference: 'NC-2026-0007',
      ncTitle: 'Fuite au presse-étoupe',
      status: 'DRAFT',
      issuable: true,
      partial: true,
      missingCodes: ['D1', 'D3', 'D8'],
      team: null,
      containment: null,
      recognition: null,
      disciplines: [
        discipline('D1', false, true),
        discipline('D2', true, false),
        discipline('D3', false, true),
        discipline('D4', true, false),
        discipline('D5', true, false),
        discipline('D6', true, false),
        discipline('D7', true, false),
        discipline('D8', false, true)
      ],
      seal: null,
      ...partiel
    };
  }

  /** Une chaine 5 Pourquoi rattachee a l'ecart. */
  function chaine(): FiveWhysAnalysis {
    return {
      id: 'fw-1', ncId: NC_ID, ncReference: 'NC-2026-0007',
      problem: 'Fuite au presse-étoupe', rootCause: 'Pas de plan préventif',
      steps: [{ id: 's1', position: 1, answer: 'Le joint a cédé', createdAt: '', updatedAt: '' }],
      createdAt: '', updatedAt: ''
    } as FiveWhysAnalysis;
  }

  /** Un diagramme d'Ishikawa rattache a l'ecart. */
  function diagramme(): IshikawaDiagramResponse {
    return {
      id: 'ish-1', tenantId: 't', problemStatement: 'Fuite au presse-étoupe',
      mode: 'SIX_M', status: 'DRAFT', ownerId: 'u1', ncId: NC_ID,
      createdAt: '', updatedAt: '', causes: []
    } as IshikawaDiagramResponse;
  }

  async function monter(roles: string[], capaCaseId: string | null = 'capa-9',
                        capaCases?: {
                          id: string; title: string; status: string;
                          containmentOnly?: boolean;
                        }[],
                        statut: NcResponse['status'] = 'ACTION_DEFINED'): Promise<void> {
    montees = [];
    monteePossible = true;
    svc = jasmine.createSpyObj<NcService>('NcService',
      ['getEightDReport', 'saveEightDReport', 'issueEightDReport', 'downloadEightDPdf', 'downloadEightDDraftPdf', 'getNc']);
    const ecart: NcResponse = {
      id: NC_ID, reference: 'NC-2026-0007', title: 'Fuite au presse-étoupe',
      category: 'PROCESS', severity: 'MAJOR', status: statut, origin: 'INTERNAL',
      detectedAt: '', createdAt: '', updatedAt: ''
    };
    if (capaCaseId) { ecart.capaCaseId = capaCaseId; }
    if (capaCases) { ecart.capaCases = capaCases as NcResponse['capaCases']; }
    svc.getNc.and.returnValue(of(ecart));
    fiveWhys = jasmine.createSpyObj<FiveWhysService>('FiveWhysService', ['listForNc']);
    fiveWhys.listForNc.and.returnValue(of([]));
    ishikawa = jasmine.createSpyObj<IshikawaService>('IshikawaService', ['listForNc']);
    ishikawa.listForNc.and.returnValue(of([]));
    router = jasmine.createSpyObj<Router>('Router', ['navigate']);
    dialog = jasmine.createSpyObj<MatDialog>('MatDialog', ['open']);
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);
    svc.getEightDReport.and.returnValue(of(rapport()));

    await TestBed.resetTestingModule().configureTestingModule({
      declarations: [NcEightDComponent],
      imports: [SharedModule, UiModule, NoopAnimationsModule,
                CapaActionPanelStubModule, CapaEvidencePanelStubModule, NcCauseAnalysisStubModule],
      providers: [
        { provide: NcService, useValue: svc },
        { provide: FiveWhysService, useValue: fiveWhys },
        { provide: IshikawaService, useValue: ishikawa },
        { provide: Router, useValue: router },
        { provide: MatDialog, useValue: dialog },
        { provide: MatSnackBar, useValue: snack },
        {
          provide: AuthService,
          useValue: {
            hasAnyRole: () => roles.length > 0,
            stepUp: (retour: string) => { montees.push(retour); return monteePossible; }
          }
        },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ id: NC_ID }) } }
        }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(NcEightDComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
    fixture.detectChanges();
  }

  function hote(): HTMLElement {
    return fixture.nativeElement as HTMLElement;
  }

  // ---------- lecture ----------

  it('affiche les huit disciplines du serveur, sans en recomposer aucune', async () => {
    await monter(['QUALITY_MANAGER']);

    expect(hote().querySelectorAll('[data-test="discipline"]').length).toBe(8);
    expect(hote().textContent).toContain('NC-2026-0007');
  });

  /**
   * UNE RUBRIQUE VIDE SE LAISSE VIDE. « Non renseigné. » s'inscrivait sous
   * chaque discipline sans contenu : un constat de manque, répété, dans un
   * document qu'on relit avant de le remettre. Ce qui manque reste dit là où
   * c'est utile — le libellé de provenance distingue « rien à dire » de « on
   * n'a pas cherché », et le bandeau « partiel » nomme les disciplines vides.
   */
  it('laisse une discipline vide sans annoncer qu\'elle l\'est', async () => {
    await monter(['QUALITY_MANAGER']);

    expect(hote().querySelectorAll('[data-test="discipline-vide"]').length).toBe(0);
    expect(hote().textContent).not.toContain('Non renseigné');
    // Le libellé de provenance, lui, ne survit qu'à la discipline vide : servie,
    // elle ne le porte plus, et la ligne disparaît avec lui au lieu de laisser
    // un blanc.
    expect(hote().textContent).toContain('rien à agréger');
    expect(hote().querySelectorAll('[data-test="discipline-source"]').length).toBe(3);
  });

  // ---------- ce que la discipline montre en colonnes ----------

  /**
   * L'EQUIPE SE LIT EN COLONNES, et l'ecran rend le tableau du serveur au lieu
   * d'en refabriquer un : une liste de noms ici et un tableau dans le PDF
   * finiraient par diverger.
   */
  it('rend le tableau que porte la discipline, l\'equipe du D1', async () => {
    await monter(['QUALITY_MANAGER']);
    const avecEquipe = rapport();
    avecEquipe.disciplines[0] = {
      ...avecEquipe.disciplines[0],
      sourced: true,
      sourceLabel: '',
      lines: [],
      fields: [],
      tables: [{
        caption: '',
        columns: ['Nom et prénom', 'Adresse mail', 'Rôle'],
        rows: [['Ada Lovelace', 'ada@exemple.fr', 'Pilote']]
      }]
    };
    svc.getEightDReport.and.returnValue(of(avecEquipe));
    (component as unknown as { reload$: { next(v: void): void } }).reload$.next();
    fixture.detectChanges();

    const tableau = hote().querySelector('[data-test="8d-tableau-D1"]');
    expect(tableau).withContext('le D1 porte le tableau de l\'equipe').not.toBeNull();
    expect(tableau?.textContent).toContain('Ada Lovelace');
    expect(tableau?.textContent).toContain('ada@exemple.fr');
    expect(tableau?.textContent).toContain('Pilote');
  });

  /**
   * LES TABLEAUX D'ACTIONS NE SE RENDENT PAS DEUX FOIS. Le serveur les porte
   * aussi -- le document emis en a besoin --, mais l'ecran a juste en dessous
   * un panneau qui montre les memes actions ET les fait avancer. Les rendre
   * ici en donnerait deux, dont un mort.
   */
  it('ne redouble pas le tableau des actions sous la discipline qui le manoeuvre', async () => {
    await monter(['QUALITY_MANAGER']);
    const avecActions = rapport();
    avecActions.disciplines[4] = {
      ...avecActions.disciplines[4],
      tables: [{
        caption: 'Dossier A',
        columns: ['Action', 'Responsable', 'Échéance', 'État'],
        rows: [['Remplacer le joint', 'Grace', '10/09/2026', 'Faite']]
      }]
    };
    svc.getEightDReport.and.returnValue(of(avecActions));
    (component as unknown as { reload$: { next(v: void): void } }).reload$.next();
    fixture.detectChanges();

    expect(hote().querySelector('[data-test="8d-tableau-D5"]')).toBeNull();
    expect(component.tableauxFiges(avecActions.disciplines[4])).toEqual([]);
  });

  // ---------- la reconnaissance, seule saisie restante ----------

  /**
   * ELLE EST DANS SA DISCIPLINE. Les trois champs vivaient dans un cadre en
   * haut de page : on ecrivait l'equipe dans un formulaire et on la relisait
   * vingt lignes plus bas. L'equipe et l'endiguement viennent desormais de la
   * fiche et du dossier CAPA ; la reconnaissance n'a aucune source.
   */
  it('saisit la reconnaissance dans la carte du D8, et nulle part ailleurs', async () => {
    await monter(['QUALITY_MANAGER']);

    const champs = hote().querySelectorAll('[data-test="8d-recognition"]');
    expect(champs.length).toBe(1);
    const cartes = hote().querySelectorAll('[data-test="discipline"]');
    expect(cartes[7].querySelector('[data-test="8d-recognition"]'))
      .withContext('la saisie est sous le D8')
      .not.toBeNull();
    expect(hote().textContent).not.toContain('Les trois disciplines à saisir');
  });

  /**
   * ON RENVOIE CE QU'ON N'AFFICHE PLUS. Un brouillon d'avant peut porter un D1
   * et un D3 tapes a la main ; les taire a l'enregistrement les effacerait au
   * premier mot ajoute au D8.
   */
  it('enregistre sans effacer les saisies que l\'ecran ne montre plus', async () => {
    await monter(['QUALITY_MANAGER']);
    svc.getEightDReport.and.returnValue(of(rapport({ team: 'Ada\nGrace', containment: 'Tri' })));
    (component as unknown as { reload$: { next(v: void): void } }).reload$.next();
    fixture.detectChanges();
    svc.saveEightDReport.and.returnValue(of(rapport()));

    component.form.patchValue({ recognition: 'Merci a l\'equipe' });
    component.enregistrer();

    expect(svc.saveEightDReport).toHaveBeenCalledWith(NC_ID, {
      team: 'Ada\nGrace', containment: 'Tri', recognition: 'Merci a l\'equipe'
    });
  });

  it('signale un rapport partiel et nomme les disciplines manquantes', async () => {
    await monter(['QUALITY_MANAGER']);

    expect(hote().querySelector('[data-test="badge-partiel"]')).toBeTruthy();
    expect(hote().textContent).toContain('D1, D3, D8');
  });

  it('reprend les trois saisies déjà enregistrées', async () => {
    await monter(['QUALITY_MANAGER']);
    svc.getEightDReport.and.returnValue(of(rapport({ team: 'Ada\nGrace', containment: 'Tri' })));
    (component as unknown as { reload$: { next(v: void): void } }).reload$.next();
    fixture.detectChanges();

    expect(component.form.getRawValue().team).toBe('Ada\nGrace');
    expect(component.form.getRawValue().containment).toBe('Tri');
  });

  // ---------- rôles ----------

  it('cache les gestes d\'écriture à qui n\'a pas le rôle', async () => {
    await monter([]);

    expect(hote().querySelector('[data-test="enregistrer"]')).toBeNull();
    expect(component.form.disabled).toBeTrue();
  });

  /**
   * UN SEUL BOUTON SORT LE RAPPORT, et il est offert à tous : lire son 8D en
   * brouillon ne demande aucun droit d'écriture. C'est la VERSION FINALE qui
   * en demande un, et la fenêtre la refuse à qui ne peut pas écrire.
   */
  it('offre l’export à qui n’a pas le rôle, mais pas la version finale', async () => {
    await monter([]);
    dialog.open.and.returnValue({ afterClosed: () => of(undefined) } as MatDialogRef<unknown>);

    expect(hote().querySelector('[data-test="exporter"]')).toBeTruthy();

    component.exporter(rapport({ issuable: true }));

    const donnees = dialog.open.calls.mostRecent().args[1]?.data as { finaleDisponible: boolean };
    expect(donnees.finaleDisponible).toBeFalse();
  });

  it('ouvre la version finale au manager qualité quand la NC est clôturée', async () => {
    await monter(['QUALITY_MANAGER']);
    dialog.open.and.returnValue({ afterClosed: () => of(undefined) } as MatDialogRef<unknown>);

    component.exporter(rapport({ issuable: true }));

    const donnees = dialog.open.calls.mostRecent().args[1]?.data as {
      finaleDisponible: boolean; partiel: boolean; reference: string;
    };
    expect(donnees.finaleDisponible).toBeTrue();
    expect(donnees.partiel).toBeTrue();
    expect(donnees.reference).toBe('NC-2026-0007');
  });

  // ---------- écriture ----------

  it('enregistre les trois disciplines saisies', async () => {
    await monter(['QUALITY_MANAGER']);
    svc.saveEightDReport.and.returnValue(of(rapport({ team: 'Ada' })));
    component.form.setValue({ team: 'Ada', containment: 'Tri à 100 %', recognition: 'Merci' });

    component.enregistrer();

    expect(svc.saveEightDReport).toHaveBeenCalledWith(NC_ID, {
      team: 'Ada', containment: 'Tri à 100 %', recognition: 'Merci'
    });
  });

  /**
   * LE PALIER NE S'OBTIENT QU'EN LE DEMANDANT. Une connexion ordinaire vaut le
   * palier simple MEME si un code a ete saisi a l'ouverture de session : sans
   * ce chemin, la version finale restait hors d'atteinte depuis cet ecran quoi
   * que l'on fasse a la connexion, et « Emission impossible » ne disait pas le
   * geste qui debloque.
   */
  it('propose de se réauthentifier quand le serveur réclame le second facteur', async () => {
    await monter(['QUALITY_MANAGER']);
    const action = new Subject<void>();
    snack.open.and.returnValue({ onAction: () => action.asObservable() } as MatSnackBarRef<TextOnlySnackBar>);
    dialog.open.and.returnValue({ afterClosed: () => of('FINALE') } as MatDialogRef<unknown>);
    svc.issueEightDReport.and.returnValue(throwError(() => ({
      status: 403, error: { type: 'https://qualitos.io/errors/step-up-required' }
    })));

    component.exporter(rapport({ issuable: true }));
    action.next();

    // ON REVIENT SUR LE RAPPORT, pas sur un ecran d'accueil qu'il faudrait
    // reparcourir pour retrouver le geste qu'on venait de faire.
    expect(montees).toEqual([`/nc/${NC_ID}/8d`]);
    // RIEN N'EST FIGE : le refus n'a remis aucun document.
    expect(svc.downloadEightDPdf).not.toHaveBeenCalled();
  });

  /**
   * UN MANQUE DE DROIT REPOND LUI AUSSI 403 : proposer un code a usage unique a
   * qui n'a pas le droit d'emettre l'enverrait recommencer pour rien. Le refus
   * se reconnait a son TYPE.
   */
  it('n’offre pas le second facteur quand le 403 n’est pas un refus de palier', async () => {
    await monter(['QUALITY_MANAGER']);
    const action = new Subject<void>();
    snack.open.and.returnValue({ onAction: () => action.asObservable() } as MatSnackBarRef<TextOnlySnackBar>);
    dialog.open.and.returnValue({ afterClosed: () => of('FINALE') } as MatDialogRef<unknown>);
    svc.issueEightDReport.and.returnValue(throwError(() => ({
      status: 403, error: { type: 'https://qualitos.io/errors/forbidden', detail: 'Droit manquant' }
    })));

    component.exporter(rapport({ issuable: true }));
    action.next();

    expect(montees).toEqual([]);
  });

  /** Le palier n'existe pas partout : on le dit, au lieu de ne rien faire. */
  it('dit que le second facteur est indisponible quand l’environnement ne le sait pas', async () => {
    await monter(['QUALITY_MANAGER']);
    monteePossible = false;
    const action = new Subject<void>();
    snack.open.and.returnValue({ onAction: () => action.asObservable() } as MatSnackBarRef<TextOnlySnackBar>);
    dialog.open.and.returnValue({ afterClosed: () => of('FINALE') } as MatDialogRef<unknown>);
    svc.issueEightDReport.and.returnValue(throwError(() => ({
      status: 403, error: { type: 'https://qualitos.io/errors/step-up-required' }
    })));

    component.exporter(rapport({ issuable: true }));
    action.next();

    expect(montees).toEqual([`/nc/${NC_ID}/8d`]);
    expect(snack.open.calls.mostRecent().args[0]).toContain('indisponible');
  });

  it('n\'émet rien si l\'on renonce devant la fenêtre d\'export', async () => {
    await monter(['QUALITY_MANAGER']);
    dialog.open.and.returnValue({ afterClosed: () => of(undefined) } as MatDialogRef<unknown>);

    component.exporter(rapport({ issuable: true }));

    expect(svc.issueEightDReport).not.toHaveBeenCalled();
    expect(svc.downloadEightDDraftPdf).not.toHaveBeenCalled();
  });

  /**
   * ON A DEMANDÉ UN DOCUMENT, PAS UN CHANGEMENT D'ÉTAT. L'émission était un
   * geste à part, et sortir le PDF demandait un second clic sur un bouton qui
   * venait de changer de sens.
   */
  it('émet et remet le document quand on choisit la version finale', async () => {
    await monter(['DIRECTOR_QUALITY']);
    dialog.open.and.returnValue({ afterClosed: () => of('FINALE') } as MatDialogRef<unknown>);
    svc.issueEightDReport.and.returnValue(of(rapport({ status: 'ISSUED', issuable: false })));
    // LE FICHIER DOIT ARRIVER, et c'est le clic sur le lien qui le prouve :
    // `toHaveBeenCalledWith` est satisfait dès que l'argument est évalué, donc
    // bien avant que le document ne parte. Le verrou de l'émission était
    // encore posé quand le téléchargement démarrait, et celui-ci renonçait en
    // silence : l'émission réussissait sans qu'aucun fichier n'arrive.
    const lien = document.createElement('a');
    spyOn(lien, 'click');
    spyOn(document, 'createElement').and.returnValue(lien);
    spyOn(URL, 'createObjectURL').and.returnValue('blob:final');
    spyOn(URL, 'revokeObjectURL');
    svc.downloadEightDPdf.and.returnValue(of(new HttpResponse({
      body: new Blob(['%PDF']),
      headers: new HttpHeaders({ 'Content-Disposition': 'attachment; filename="8d-scelle.pdf"' })
    })));

    component.exporter(rapport({ issuable: true }));

    expect(svc.issueEightDReport).toHaveBeenCalledWith(NC_ID);
    expect(lien.download).toBe('8d-scelle.pdf');
    expect(lien.click).toHaveBeenCalled();
  });

  /**
   * UNE SEULE MISE EN GARDE. La fenêtre d'export dit déjà ce qu'engage la
   * version finale ; une confirmation derrière en ferait une seconde, sur un
   * geste que l'on vient d'énoncer.
   */
  it('n\'ouvre pas de seconde fenêtre avant d\'émettre', async () => {
    await monter(['QUALITY_MANAGER']);
    dialog.open.and.returnValue({ afterClosed: () => of('FINALE') } as MatDialogRef<unknown>);
    svc.issueEightDReport.and.returnValue(of(rapport({ status: 'ISSUED', issuable: false })));
    // L'émission remet le document dans la foulée : sans cette réponse, le
    // téléchargement partirait sur un flux absent.
    svc.downloadEightDPdf.and.returnValue(of(new HttpResponse({
      body: new Blob(['%PDF']),
      headers: new HttpHeaders({ 'Content-Disposition': 'attachment; filename="8d.pdf"' })
    })));

    component.exporter(rapport({ issuable: true }));

    expect(dialog.open).toHaveBeenCalledTimes(1);
  });

  it('remet le brouillon quand on le choisit', async () => {
    await monter(['QUALITY_MANAGER']);
    dialog.open.and.returnValue({ afterClosed: () => of('BROUILLON') } as MatDialogRef<unknown>);
    const lien = document.createElement('a');
    spyOn(lien, 'click');
    spyOn(document, 'createElement').and.returnValue(lien);
    spyOn(URL, 'createObjectURL').and.returnValue('blob:brouillon');
    spyOn(URL, 'revokeObjectURL');
    svc.downloadEightDDraftPdf.and.returnValue(of(new HttpResponse({
      body: new Blob(['%PDF']),
      headers: new HttpHeaders({
        'Content-Disposition': 'attachment; filename="8d-brouillon.pdf"'
      })
    })));

    component.exporter(rapport({ issuable: true }));

    expect(lien.download).toBe('8d-brouillon.pdf');
    expect(lien.click).toHaveBeenCalled();
    // RIEN N'EST FIGÉ pour obtenir ce document : ni signature, ni ancrage.
    expect(svc.issueEightDReport).not.toHaveBeenCalled();
  });

  /**
   * LE PDF N'EXISTE PAS AVANT LA CLOTURE, et l'ecran le dit au lieu de
   * proposer une emission que le serveur repousse. « Exporter » ouvrait la
   * fenetre « Emettre avant d'exporter ? », l'appel partait, le serveur
   * refusait, et l'ecran restait en brouillon sans un mot.
   */
  it('éteint la version finale tant que l’écart n’est pas clos', async () => {
    await monter(['QUALITY_MANAGER']);
    dialog.open.and.returnValue({ afterClosed: () => of(undefined) } as MatDialogRef<unknown>);

    component.exporter(rapport({ issuable: false }));

    const donnees = dialog.open.calls.mostRecent().args[1]?.data as {
      finaleDisponible: boolean;
    };
    // LE BROUILLON RESTE OFFERT : relire son 8D ne demande pas d'avoir clos
    // l'ecart. C'est la version finale, et elle seule, qui attend la cloture.
    expect(donnees.finaleDisponible).toBeFalse();
    expect(svc.issueEightDReport).not.toHaveBeenCalled();
    expect(svc.downloadEightDPdf).not.toHaveBeenCalled();
  });

  /**
   * LE RAPPORT ÉMIS N'A PLUS QU'UNE SORTIE : son contenu est figé, et le
   * brouillon n'aurait rien d'autre à montrer que le document scellé. Poser la
   * question ferait croire qu'il reste un choix.
   */
  it('remet directement le document d’un rapport déjà émis', async () => {
    await monter(['QUALITY_MANAGER']);
    svc.downloadEightDPdf.and.returnValue(of(new HttpResponse({
      body: new Blob(['%PDF-'], { type: 'application/pdf' }),
      headers: new HttpHeaders({ 'Content-Disposition': 'attachment; filename="8d.pdf"' })
    })));

    component.exporter(rapport({ status: 'ISSUED', issuable: false }));

    expect(dialog.open).not.toHaveBeenCalled();
    expect(svc.downloadEightDPdf).toHaveBeenCalledWith(NC_ID);
  });

  it('affiche le sceau et propose le PDF quand le rapport est émis', async () => {
    await monter(['QUALITY_MANAGER']);
    svc.getEightDReport.and.returnValue(of(rapport({
      status: 'ISSUED',
      issuable: false,
      seal: {
        sha256Hex: 'f'.repeat(64), anchorTxRef: 'tx-1', verificationCode: 'CODE1234567890123456',
        issuedAt: '2026-09-13T10:00:00Z', issuedByName: 'Ada Lovelace'
      }
    })));
    (component as unknown as { reload$: { next(v: void): void } }).reload$.next();
    fixture.detectChanges();

    expect(hote().querySelector('[data-test="sceau"]')).toBeTruthy();
    expect(hote().querySelector('[data-test="exporter"]')).toBeTruthy();
    // Scellé : le formulaire de saisie disparaît.
    expect(hote().querySelector('[data-test="enregistrer"]')).toBeNull();
  });

  // ---------- téléchargement ----------

  it('enregistre le PDF sous le nom que le serveur propose', async () => {
    await monter(['QUALITY_MANAGER']);
    const lien = document.createElement('a');
    spyOn(lien, 'click');
    spyOn(document, 'createElement').and.returnValue(lien);
    spyOn(URL, 'createObjectURL').and.returnValue('blob:x');
    const revoke = spyOn(URL, 'revokeObjectURL');
    svc.downloadEightDPdf.and.returnValue(of(new HttpResponse({
      body: new Blob(['%PDF']),
      headers: new HttpHeaders({ 'Content-Disposition': 'attachment; filename="8d-nc-2026-0007.pdf"' }),
      status: 200
    })));

    component.telecharger();

    expect(lien.download).toBe('8d-nc-2026-0007.pdf');
    expect(lien.click).toHaveBeenCalled();
    expect(revoke).toHaveBeenCalledWith('blob:x');
  });

  it('prévient quand le téléchargement échoue, sans casser l\'écran', async () => {
    await monter(['QUALITY_MANAGER']);
    svc.downloadEightDPdf.and.returnValue(throwError(() => ({ status: 409 })));

    component.telecharger();

    expect(snack.open).toHaveBeenCalled();
  });

  it('revient à la fiche de la non-conformité', async () => {
    await monter(['QUALITY_MANAGER']);

    component.retour();

    expect(router.navigate).toHaveBeenCalledWith(['/nc', NC_ID]);
  });

  it('prévient quand l\'enregistrement échoue, et la saisie reste à l\'écran', async () => {
    await monter(['QUALITY_MANAGER']);
    svc.saveEightDReport.and.returnValue(throwError(() => ({ status: 409 })));
    component.form.setValue({ team: 'Ada', containment: '', recognition: '' });

    component.enregistrer();

    expect(snack.open).toHaveBeenCalled();
    expect(component.form.getRawValue().team).toBe('Ada');
  });

  it('n\'enregistre rien quand une saisie dépasse la taille de la colonne', async () => {
    await monter(['QUALITY_MANAGER']);
    component.form.setValue({ team: 'x'.repeat(4001), containment: '', recognition: '' });

    component.enregistrer();

    // Inutile d'aller chercher un 422 pour l'apprendre : la limite est celle de la colonne.
    expect(svc.saveEightDReport).not.toHaveBeenCalled();
  });

  it('prévient quand l\'émission échoue', async () => {
    await monter(['QUALITY_MANAGER']);
    dialog.open.and.returnValue({ afterClosed: () => of(true) } as MatDialogRef<unknown>);
    svc.issueEightDReport.and.returnValue(throwError(() => ({ status: 409 })));

    component.emettre(rapport());

    expect(snack.open).toHaveBeenCalled();
  });

  it('retombe sur un nom par défaut quand l\'en-tête n\'est pas exposé', async () => {
    await monter(['QUALITY_MANAGER']);
    const lien = document.createElement('a');
    spyOn(lien, 'click');
    spyOn(document, 'createElement').and.returnValue(lien);
    spyOn(URL, 'createObjectURL').and.returnValue('blob:y');
    spyOn(URL, 'revokeObjectURL');
    svc.downloadEightDPdf.and.returnValue(of(new HttpResponse({
      body: new Blob(['%PDF']), headers: new HttpHeaders(), status: 200
    })));

    component.telecharger();

    // `Content-Disposition` n'est lisible du navigateur que s'il est EXPOSÉ par CORS.
    expect(lien.download).toBe('rapport-8d.pdf');
  });

  it('prévient quand la réponse ne porte aucun document', async () => {
    await monter(['QUALITY_MANAGER']);
    svc.downloadEightDPdf.and.returnValue(of(new HttpResponse<Blob>({ body: null, status: 200 })));

    component.telecharger();

    expect(snack.open).toHaveBeenCalled();
  });

  // ---------- les blocs vivants : D4, D5, D6 (ADR 0115) ----------

  /**
   * Le 8D disait le D4 en lignes de texte : on y lisait la cause retenue sans
   * voir le raisonnement qui y mene, alors que c'est le raisonnement qu'un
   * auditeur vient regarder.
   */
  it('dessine l\u2019analyse de cause sous le D4, et nulle part ailleurs', async () => {
    await monter(['QUALITY_MANAGER']);
    fiveWhys.listForNc.and.returnValue(of([chaine()]));
    ishikawa.listForNc.and.returnValue(of([diagramme()]));
    component.ngOnInit();
    fixture.detectChanges();

    const figures = fixture.debugElement.queryAll(By.directive(NcCauseAnalysisStubComponent));
    expect(figures.length).toBe(1);
    const instance = figures[0].componentInstance as NcCauseAnalysisStubComponent;
    expect(instance.fiveWhys.length).toBe(1);
    expect(instance.ishikawa.length).toBe(1);
    expect(fixture.nativeElement.querySelector('[data-test="8d-analyse-de-cause"]')).not.toBeNull();
  });

  /**
   * LA NOTE DU D4 SE LIT AUSSI A L'ECRAN.
   *
   * <p>Elle est dans le texte agrege, donc dans le document emis. Mais l'ecran
   * masque TOUT le texte du D4 des qu'une figure est chargee -- parce que la
   * figure redit la cause retenue -- et la note, elle, n'est dite par aucune
   * figure. Masquee avec le reste, elle aurait figure dans le PDF et nulle part
   * a l'ecran : c'est exactement le genre d'ecart silencieux entre les deux
   * lectures du meme dossier que ce rapport existe pour eviter.
   */
  it('montre la note du D4 à côté des schémas', async () => {
    await monter(['QUALITY_MANAGER']);
    svc.getNc.and.returnValue(of({
      id: NC_ID, reference: 'NC-2026-0007', title: 'Fuite au presse-étoupe',
      category: 'PROCESS', severity: 'MAJOR', status: 'ACTION_DEFINED', origin: 'INTERNAL',
      detectedAt: '', createdAt: '', updatedAt: '',
      causeAnalysisComment: 'Piste fournisseur écartée : lot conforme au contrôle'
    } as NcResponse));
    fiveWhys.listForNc.and.returnValue(of([chaine()]));
    component.ngOnInit();
    fixture.detectChanges();

    const note = fixture.nativeElement.querySelector('[data-test="8d-note-analyse"]');
    expect(note).not.toBeNull();
    expect(note.textContent).toContain('Piste fournisseur');
  });

  // Sans note, pas de bloc : une étiquette « Commentaires » au-dessus du vide
  // se lirait comme une panne de chargement.
  it('n’ouvre pas le bloc de la note quand l’écart n’en porte pas', async () => {
    await monter(['QUALITY_MANAGER']);
    fiveWhys.listForNc.and.returnValue(of([chaine()]));
    component.ngOnInit();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('[data-test="8d-note-analyse"]')).toBeNull();
  });

  // Une carte vide se lirait comme une panne : sans analyse rattachee, le bloc
  // n'apparait pas -- le texte agrege de la discipline, lui, dit deja ce qu'il sait.
  it('n\u2019ouvre aucun bloc d\u2019analyse quand l\u2019\u00e9cart n\u2019en porte aucune', async () => {
    await monter(['QUALITY_MANAGER']);

    expect(fixture.debugElement.queryAll(By.directive(NcCauseAnalysisStubComponent)).length).toBe(0);
  });

  /**
   * Le D3, le D5 et le D6 nomment trois gestes DIFFERENTS : proteger le client,
   * corriger la cause, prevenir la recidive. Chacun recoit donc le tableau de SA
   * nature -- un tableau complet repete sous trois titres laisserait chercher,
   * sous chacun, ses lignes.
   *
   * <p>Le D3 garde en plus son champ de saisie : un endiguement est souvent
   * decide avant qu'aucun dossier CAPA n'existe, et ce texte-la est le seul que
   * le PDF portera. Sans son tableau, une action de nature CONTAINMENT
   * (ADR 0115) ne s'affichait nulle part dans le rapport.
   *
   * <p>Le D5 ne montre QUE les correctives. Ni l'endiguement -- il est deja le
   * tableau du D3, juste au-dessus --, ni la prevention : elle est celui du D7.
   * Elle y figurait, et chaque action preventive se lisait donc DEUX FOIS dans
   * le meme rapport, sous deux disciplines, comme si l'ecart avait ete traite
   * deux fois. La fiche de l'ecart faisait deja cette separation : l'ecran et
   * le rapport ne montraient pas le meme dossier.
   */
  it("donne au D3 l'endiguement, au D5 les correctives, au D7 les pr\u00e9ventives", async () => {
    await monter(['QUALITY_MANAGER']);

    const tableaux = fixture.debugElement.queryAll(By.directive(CapaActionPanelStubComponent));
    expect(tableaux.length).toBe(3);
    const natures = tableaux.map(t => (t.componentInstance as CapaActionPanelStubComponent).natures);
    expect(natures).toEqual([
      ['CONTAINMENT'], ['CORRECTIVE'], ['PREVENTIVE']]);
    const dossiers = tableaux.map(t => (t.componentInstance as CapaActionPanelStubComponent).capaCaseIds);
    expect(dossiers).toEqual([['capa-9'], ['capa-9'], ['capa-9']]);
  });

  /**
   * LE D6 DEPOSE UNE PREUVE, IL N'AJOUTE PAS UNE ACTION.
   *
   * <p>« Implementation and evidence » portait le tableau des actions
   * preventives -- qui est le D7 -- et rien n'y deposait la piece qui demontre
   * que le probleme a cesse (ISO 9001 10.2). La fiche de l'ecart faisait deja
   * cette difference ; le rapport ne la faisait pas.
   *
   * <p>Le statut du dossier est passe avec lui : clos, ses preuves se relisent
   * mais ne changent plus. Sans lui, le rapport offrirait un depot que le
   * serveur refusera.
   */
  it('donne au D6 le d\u00e9p\u00f4t des preuves, et non un tableau d\u2019actions', async () => {
    await monter(['QUALITY_MANAGER'], 'capa-9', [
      { id: 'capa-9', title: 'Dossier de l\u2019escalade', status: 'IN_PROGRESS' }
    ]);

    expect(fixture.nativeElement.querySelector('[data-test="8d-preuves"]')).not.toBeNull();
    const panneaux = fixture.debugElement.queryAll(By.directive(CapaEvidencePanelStubComponent));
    expect(panneaux.length).toBe(1);
    const panneau = panneaux[0].componentInstance as CapaEvidencePanelStubComponent;
    expect(panneau.capaCaseId).toBe('capa-9');
    expect(panneau.statut).toBe('IN_PROGRESS');

    expect(component.montreLesPreuves('D6')).toBe(true);
    ['D1', 'D2', 'D3', 'D4', 'D5', 'D7', 'D8'].forEach(
      code => expect(component.montreLesPreuves(code)).toBe(false));
  });

  /**
   * LA COLONNE « PREUVE » D'UNE ACTION : au D3 et au D7, jamais au D5.
   *
   * <p>La pièce d'une action atteste que CE geste-là a été fait — un
   * endiguement qu'on montre, une barrière qu'on installe. Le D5 supprime la
   * cause, et ce qu'il a à démontrer n'est pas « l'action a été faite » mais
   * « le problème a cessé » : cela se prouve au D6, sur le dossier.
   */
  it('donne la colonne « Preuve » au D3 et au D7, jamais au D5', async () => {
    await monter(['QUALITY_MANAGER']);

    expect(component.montreLaColonnePreuve('D3')).toBe(true);
    expect(component.montreLaColonnePreuve('D7')).toBe(true);
    expect(component.montreLaColonnePreuve('D5')).toBe(false);
  });

  /**
   * LE D6 ATTESTE LES ACTIONS CORRECTIVES, et l'endiguement n'en est pas une.
   *
   * <p>Bloquer un lot arrete l'effet et laisse la cause entiere (ISO 9001
   * 10.2) : on demandait donc au dossier d'endiguement une preuve
   * d'efficacite qu'il ne peut pas donner. Son geste se lit au D3.
   */
  it('écarte du D6 le dossier qui n\'endigue que', async () => {
    await monter(['QUALITY_MANAGER'], 'capa-9', [
      { id: 'capa-end', title: 'Bloquer le lot', status: 'OPEN', containmentOnly: true },
      { id: 'capa-9', title: 'Reviser la frequence', status: 'IN_PROGRESS' }
    ]);

    const panneaux = fixture.debugElement.queryAll(By.directive(CapaEvidencePanelStubComponent));
    expect(panneaux.length).toBe(1);
    expect((panneaux[0].componentInstance as CapaEvidencePanelStubComponent).capaCaseId)
      .toBe('capa-9');
  });

  it('dit où iront les preuves quand l\'écart n\'a QUE de l\'endiguement', async () => {
    await monter(['QUALITY_MANAGER'], 'capa-end', [
      { id: 'capa-end', title: 'Bloquer le lot', status: 'OPEN', containmentOnly: true }
    ]);

    expect(fixture.nativeElement.querySelector('[data-test="8d-preuves"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-test="8d-preuves-vide"]')).not.toBeNull();
  });

  /**
   * Un dossier dont le serveur n'a RIEN dit se montre : `containmentOnly`
   * absent veut dire « on ne sait pas », et on ne cache pas une preuve sur
   * une supposition.
   */
  it('montre au D6 le dossier dont on ignore la nature', async () => {
    await monter(['QUALITY_MANAGER'], 'capa-9', [
      { id: 'capa-9', title: 'Dossier ancien', status: 'OPEN' }
    ]);

    expect(fixture.debugElement.queryAll(
      By.directive(CapaEvidencePanelStubComponent)).length).toBe(1);
  });

  /**
   * Sans dossier, on dit a quelle condition le depot s'ouvrira : une etiquette
   * « Preuves » au-dessus du vide se lirait comme une panne de chargement.
   */
  it('dit o\u00f9 iront les preuves quand l\u2019\u00e9cart n\u2019a pas de dossier', async () => {
    await monter(['QUALITY_MANAGER'], null);

    expect(fixture.nativeElement.querySelector('[data-test="8d-preuves"]')).toBeNull();
    expect(fixture.nativeElement.querySelector('[data-test="8d-preuves-vide"]')).not.toBeNull();
    expect(fixture.debugElement.queryAll(
      By.directive(CapaEvidencePanelStubComponent)).length).toBe(0);
  });

  /**
   * Le rapport montre TOUS les dossiers de l'ecart, pas seulement celui de
   * l'escalade.
   *
   * <p>Un dossier ouvert depuis le registre CAPA en citant la reference de
   * l'ecart y est bel et bien rattache -- il retenait meme sa cloture -- mais
   * l'ecran ne lisait que `capaCaseId`, le premier : ses actions
   * n'apparaissaient nulle part dans le 8D.
   */
  /**
   * LE RAPPORT EST UN RESUME, et ses deux panneaux le savent. Il rappelle les
   * actions du dossier et leurs pieces pour qu'on les relise et qu'on les
   * remette au client ; il y proposait chaque geste du dossier -- ouvrir une
   * ligne, avancer une action, l'effacer, joindre ou retirer une piece. Les
   * gestes se decident la ou ils s'inscrivent : la fiche de l'ecart, le
   * dossier CAPA.
   */
  it('passe ses tableaux et ses preuves en lecture seule', async () => {
    await monter(['QUALITY_MANAGER'], 'capa-9', [
      { id: 'capa-9', title: 'Dossier de l’escalade', status: 'IN_PROGRESS' }
    ]);

    const tableaux = fixture.debugElement.queryAll(
      By.directive(CapaActionPanelStubComponent));
    expect(tableaux.length).toBeGreaterThan(0);
    tableaux.forEach(t =>
      expect((t.componentInstance as CapaActionPanelStubComponent).lectureSeule).toBeTrue());

    const preuves = fixture.debugElement.queryAll(
      By.directive(CapaEvidencePanelStubComponent));
    expect(preuves.length).toBeGreaterThan(0);
    preuves.forEach(p => {
      const panneau = p.componentInstance as CapaEvidencePanelStubComponent;
      expect(panneau.lectureSeule).toBeTrue();
      expect(panneau.sansAide).toBeTrue();
    });
  });

  /**
   * LE RAPPORT SE RELIT AVANT DE SE FIGER. Le PDF n'existait qu'apres
   * l'emission, et l'emission exige l'ecart clos ET un second facteur : relire
   * son 8D sur papier, ou le faire relire, demandait de s'engager avant d'avoir
   * lu. L'initiateur comme le validateur restaient sans document.
   */
  it('enregistre le rapport en PDF sans l’emettre', async () => {
    await monter(['QUALITY_MANAGER']);
    const blob = new Blob(['%PDF-'], { type: 'application/pdf' });
    svc.downloadEightDDraftPdf.and.returnValue(of(new HttpResponse({
      body: blob,
      headers: new HttpHeaders({
        'Content-Disposition': 'attachment; filename="8d-nc-2026-0007-brouillon.pdf"'
      })
    })));
    // LE BROUILLON PASSE PAR LA MEME PORTE QUE LE RESTE : un seul bouton sort
    // le rapport, et la fenetre demande laquelle des deux sorties on veut.
    dialog.open.and.returnValue({ afterClosed: () => of('BROUILLON') } as MatDialogRef<unknown>);

    (hote().querySelector('[data-test="exporter"]') as HTMLButtonElement).click();

    expect(svc.downloadEightDDraftPdf).toHaveBeenCalledWith(NC_ID);
    // AUCUNE EMISSION : rien n'est fige, signe ni ancre pour obtenir ce document.
    expect(svc.issueEightDReport).not.toHaveBeenCalled();
  });

  /**
   * EMIS, LE DOCUMENT SCELLE EST LE SEUL QUI VAILLE : deux documents concurrents
   * du meme 8D semeraient le doute sur celui qui fait foi.
   */
  it('efface le bouton d’enregistrement une fois le rapport emis', async () => {
    await monter(['QUALITY_MANAGER']);
    svc.getEightDReport.and.returnValue(of(rapport({ status: 'ISSUED' })));
    component.ngOnInit();
    fixture.detectChanges();

    expect(hote().querySelector('[data-test="exporter"]')).not.toBeNull();
  });

  /**
   * LE RAPPORT SE LIT, IL NE SE SAISIT PAS. Chaque tableau portait « Ajouter
   * une action » -- sur un ecart vivant comme sur un ecart clos, ou le bouton
   * etait seulement eteint : un geste propose et refuse du meme coup, dans un
   * document destine au client. Les actions s'ajoutent sur la FICHE de l'ecart,
   * qui est faite pour cela.
   */
  it('n’ouvre aucune CAPA depuis le rapport, quel que soit l’état de l’écart',
     async () => {
    for (const etat of ['CLOSED', 'ACTION_DEFINED'] as const) {
      await monter(['QUALITY_MANAGER'], 'capa-9', undefined, etat);

      const tableaux = fixture.debugElement.queryAll(By.directive(CapaActionPanelStubComponent));
      expect(tableaux.length).withContext(etat).toBeGreaterThan(0);
      tableaux.forEach(t =>
        expect((t.componentInstance as CapaActionPanelStubComponent).ajoutAutorise)
          .withContext(etat).toBeFalse());
    }
  });

  it('montre les actions de TOUS les dossiers rattaches, pas seulement du premier', async () => {
    await monter(['QUALITY_MANAGER'], 'capa-9', [
      { id: 'capa-9', title: 'Dossier de l\u2019escalade', status: 'IN_PROGRESS' },
      { id: 'capa-12', title: 'Dossier ouvert depuis le registre', status: 'OPEN' }
    ]);

    const tableaux = fixture.debugElement.queryAll(By.directive(CapaActionPanelStubComponent));
    const dossiers = tableaux.map(t => (t.componentInstance as CapaActionPanelStubComponent).capaCaseIds);
    // UN tableau par discipline, et il porte les deux dossiers.
    expect(dossiers).toEqual([
      ['capa-9', 'capa-12'], ['capa-9', 'capa-12'], ['capa-9', 'capa-12']]);
  });

  /**
   * UNE DISCIPLINE, UN TABLEAU -- quel que soit le nombre de dossiers.
   *
   * <p>Un tableau par dossier, et l'action ecrite depuis la section CAPA (qui
   * ouvre un dossier, puisqu'une CAPA porte une action) paraissait dans un
   * SECOND tableau sous le premier : on l'a vue << comme si elle refusait de se
   * mettre dans le tableau existant >> (ADR 0135).
   */
  it('ne rend qu\'UN tableau par discipline, meme avec plusieurs dossiers', async () => {
    await monter(['QUALITY_MANAGER'], 'capa-9', [
      { id: 'capa-9', title: 'Premier dossier', status: 'IN_PROGRESS' },
      { id: 'capa-12', title: 'Dossier ouvert depuis le registre', status: 'OPEN' }
    ]);

    expect(fixture.debugElement
      .queryAll(By.directive(CapaActionPanelStubComponent)).length).toBe(3);
  });

  /**
   * LE RAPPORT CITE SON ECART, pour qu'une discipline puisse y ouvrir une CAPA.
   * Sans la reference, le panneau retire son bouton d'ajout plutot que d'ouvrir
   * un dossier orphelin, que ni la fiche de l'ecart ni ce rapport ne verraient.
   */
  it('cite l\'ecart aux tableaux, pour qu\'une discipline ouvre une CAPA', async () => {
    await monter(['QUALITY_MANAGER']);

    const sources = fixture.debugElement
      .queryAll(By.directive(CapaActionPanelStubComponent))
      .map(t => (t.componentInstance as CapaActionPanelStubComponent).source);
    expect(sources.length).toBe(3);
    expect(sources.every(s => !!s?.reference)).toBeTrue();
    expect(sources[0]?.type).toBe('NON_CONFORMITY');
  });

  /**
   * L'entree passee au tableau doit etre LE MEME OBJET d'une passe de detection
   * a l'autre. Un gabarit qui appelle `naturesDe(code)` recevrait sinon un
   * tableau neuf a chaque passe : Angular y verrait une entree changee, le
   * panneau relirait le dossier CAPA par le reseau, et sa reponse declencherait
   * la passe suivante -- une requete en boucle pour un ecran immobile. Le meme
   * defaut, sur la liste des ecarts, figeait la page entiere.
   */
  /**
   * Le D5 listait le dossier (« CAPA : ... », son type, sa criticite, son
   * echeance) puis une ligne de phrase par action, JUSTE AU-DESSUS du tableau
   * qui montre ces memes actions avec leur porteur, leur avancement et leur
   * preuve -- et qu'on peut, lui, faire avancer. Deux lectures du meme fait,
   * dont une inerte.
   *
   * <p>Le texte reste dans le document emis : le PDF n'a pas de tableau, et
   * c'est ce texte-la qui est fige, signe et ancre a l'emission. On ne le
   * retire donc que de l'ecran.
   */
  it('ne redit pas, sous le D5, les lignes d’action que le tableau montre', async () => {
    await monter(['QUALITY_MANAGER']);
    svc.getEightDReport.and.returnValue(of(rapport({
      disciplines: [
        { ...discipline('D2', true, false), lines: ['Constat au presse-etoupe'] },
        {
          ...discipline('D5', true, false),
          lines: [
            'CAPA: Reprise du presse-etoupe',
            'Action [CORRECTIVE] Changer le joint — IN_PROGRESS'
          ]
        }
      ]
    })));
    component.reload();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    // Le D2 garde son texte : lui n'a pas de tableau pour le dire.
    expect(hote().textContent).toContain('Constat au presse-etoupe');
    // Le D5 ne rend plus AUCUNE de ses lignes : le tableau, juste en dessous,
    // porte le dossier et ses actions, avec leur porteur, leur avancement et
    // leur preuve -- et lui, on peut l'actionner.
    expect(hote().textContent).not.toContain('Action [CORRECTIVE] Changer le joint');
    expect(hote().textContent).not.toContain('CAPA: Reprise du presse-etoupe');
    expect(component.montreAuLieuDeDire('D5')).toBe(true);
    expect(component.montreAuLieuDeDire('D2')).toBe(false);
  });

  /** Les disciplines qui portent un tableau sont exactement D3, D5 et D7. */
  it('ne montre un tableau d\u2019actions que sous D3, D5 et D7', async () => {
    await monter(['QUALITY_MANAGER']);

    ['D3', 'D5', 'D7'].forEach(code => expect(component.montreLesActions(code)).toBe(true));
    ['D1', 'D2', 'D4', 'D6', 'D8'].forEach(
      code => expect(component.montreLesActions(code)).toBe(false));
  });

  it('passe toujours le meme tableau de natures a une discipline donnee', async () => {
    await monter(['QUALITY_MANAGER']);

    expect(component.naturesDe('D3')).toBe(component.naturesDe('D3'));
    expect(component.naturesDe('D5')).toBe(component.naturesDe('D5'));
    expect(component.naturesDe('D7')).toBe(component.naturesDe('D7'));
    // Y compris pour les disciplines qui ne montrent pas d'actions.
    expect(component.naturesDe('D1')).toBe(component.naturesDe('D2'));
    expect(component.naturesDe('D1')).toEqual([]);
  });

  it('n\u2019affiche aucun tableau d\u2019actions quand l\u2019\u00e9cart n\u2019a pas de dossier CAPA', async () => {
    await monter(['QUALITY_MANAGER'], null);

    expect(fixture.debugElement.queryAll(By.directive(CapaActionPanelStubComponent)).length).toBe(0);
  });

  // Le rapport et l'ecart se chargent par deux requetes distinctes, et le
  // rapport arrive le premier. Parti de `null`, l'ecran affirmait \u00ab aucun
  // dossier CAPA \u00bb le temps que la seconde reponde -- et pour toujours si elle
  // echouait, l'erreur n'etant qu'une trace de console.
  it('ne dit pas qu\u2019il n\u2019y a pas de dossier CAPA tant que l\u2019\u00e9cart n\u2019a pas r\u00e9pondu', async () => {
    const vides = () => fixture.debugElement
      .queryAll(By.css('[data-test^="8d-actions-vide-"]')).length;
    await monter(['QUALITY_MANAGER'], null);

    // L'ecart a repondu \u00ab pas de dossier \u00bb : la discipline le dit, avec la
    // porte pour y aller.
    expect(vides()).toBeGreaterThan(0);

    // On revient a \u00ab on ne sait pas encore \u00bb : elle doit se taire.
    component.capaCaseIds$.next(undefined);
    fixture.detectChanges();
    expect(vides()).toBe(0);
  });

  // Le D5 ne garde rien a l'ecran : le tableau porte le dossier ET ses
  // actions, et c'est lui qu'on manoeuvre. Le PDF, lui, recoit toujours le
  // texte entier -- il n'a ni tableau ni schema.
  it('retire tout le texte du D5, que le tableau porte en mieux', async () => {
    await monter(['QUALITY_MANAGER']);

    const d5: EightDDiscipline = {
      code: 'D5', title: 'D5', sourced: true, sourceLabel: '', editable: false, fields: [], tables: [],
      lines: [
        'CAPA: Reprendre le presse-\u00e9toupe',
        'Type: CORRECTIVE',
        'Criticality: MAJOR',
        'Action [CONTAINMENT] Bloquer le lot \u2014 DONE',
        '    Tri a 100 % avant expedition',
        'Action [CORRECTIVE] Changer le joint \u2014 IN_PROGRESS'
      ]
    };

    expect(component.lignesVisibles(d5)).toEqual([]);
  });

  it('garde toutes les lignes d\u2019une discipline que le tableau ne redit pas', async () => {
    await monter(['QUALITY_MANAGER']);

    // Le D6 porte des dates d'achevement et des comptes de preuves : rien que
    // le tableau des actions preventives ne montre.
    const d6: EightDDiscipline = {
      code: 'D6', title: 'D6', sourced: true, sourceLabel: '', editable: false, fields: [], tables: [],
      lines: ['Changer le joint \u2014 completed on 02/11/2026 \u2014 2 evidence item(s)']
    };

    expect(component.lignesVisibles(d6)).toEqual(d6.lines);
  });

  // Le D4 est l'autre cas, et il est conditionnel : il ne se tait que s'il a
  // un schema a montrer. Sans 5 pourquoi ni Ishikawa, sa ligne de texte est
  // la seule chose qu'on sache de la cause racine, et la masquer laisserait
  // la discipline muette sur la question meme qu'elle pose.
  it('garde le texte du D4 tant qu\u2019aucun schema de cause n\u2019est charge', async () => {
    await monter(['QUALITY_MANAGER']);

    const d4: EightDDiscipline = {
      code: 'D4', title: 'D4', sourced: true, sourceLabel: '', editable: false, fields: [], tables: [],
      lines: ['Root cause recorded on the non-conformity : Usure du roulement']
    };

    component.fiveWhys$.next([]);
    component.ishikawa$.next([]);

    expect(component.montreAuLieuDeDire('D4')).toBe(false);
    expect(component.lignesVisibles(d4)).toEqual(d4.lines);
  });

  it('retire le texte du D4 des qu\u2019un schema de cause est la', async () => {
    await monter(['QUALITY_MANAGER']);

    const d4: EightDDiscipline = {
      code: 'D4', title: 'D4', sourced: true, sourceLabel: '', editable: false, fields: [], tables: [],
      lines: ['Root cause recorded on the non-conformity : Usure du roulement']
    };

    component.fiveWhys$.next([{
      id: '5e2b7c90-1111-4aaa-9bbb-0123456789ab',
      problemStatement: 'Jeu radial hors tolerance',
      steps: [], rootCause: 'Usure du roulement'
    } as never]);

    expect(component.montreAuLieuDeDire('D4')).toBe(true);
    expect(component.lignesVisibles(d4)).toEqual([]);
  });

  // Faire avancer une action change le texte agrege des disciplines : un rapport
  // qui ne se relit pas afficherait l'etat d'avant.
  it('relit le rapport quand une action a boug\u00e9 dans un tableau', async () => {
    await monter(['QUALITY_MANAGER']);
    svc.getEightDReport.calls.reset();

    const tableau = fixture.debugElement
      .query(By.directive(CapaActionPanelStubComponent)).componentInstance as CapaActionPanelStubComponent;
    tableau.changed.emit();

    expect(svc.getEightDReport).toHaveBeenCalledTimes(1);
  });

  // Une panne d'un service d'analyse ne doit pas emporter le rapport : son texte
  // agrege est deja la, et c'est lui qui sera scelle.
  it('reste lisible quand une analyse de cause est indisponible', async () => {
    await monter(['QUALITY_MANAGER']);
    fiveWhys.listForNc.and.returnValue(throwError(() => ({ status: 503 })));
    ishikawa.listForNc.and.returnValue(throwError(() => ({ status: 503 })));
    component.ngOnInit();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelectorAll('[data-test="discipline"]').length).toBe(8);
  });

  // ---------- garde d'identifiant ----------

  it('refuse un identifiant malformé avant tout appel', async () => {
    svc = jasmine.createSpyObj<NcService>('NcService',
      ['getEightDReport', 'saveEightDReport', 'issueEightDReport', 'downloadEightDPdf']);
    router = jasmine.createSpyObj<Router>('Router', ['navigate']);
    snack = jasmine.createSpyObj<MatSnackBar>('MatSnackBar', ['open']);

    await TestBed.resetTestingModule().configureTestingModule({
      declarations: [NcEightDComponent],
      imports: [SharedModule, UiModule, NoopAnimationsModule,
                CapaActionPanelStubModule, NcCauseAnalysisStubModule],
      providers: [
        { provide: NcService, useValue: svc },
        { provide: FiveWhysService, useValue: { listForNc: () => of([]) } },
        { provide: IshikawaService, useValue: { listForNc: () => of([]) } },
        { provide: Router, useValue: router },
        { provide: MatDialog, useValue: jasmine.createSpyObj<MatDialog>('MatDialog', ['open']) },
        { provide: MatSnackBar, useValue: snack },
        { provide: AuthService, useValue: { hasAnyRole: () => true } },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap({ id: 'pas-un-identifiant!' }) } }
        }
      ]
    }).compileComponents();

    const f = TestBed.createComponent(NcEightDComponent);
    f.detectChanges();

    expect(svc.getEightDReport).not.toHaveBeenCalled();
    expect(router.navigate).toHaveBeenCalledWith(['/nc']);
  });
});
