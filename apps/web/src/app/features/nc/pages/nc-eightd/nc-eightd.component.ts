import { Component, OnInit } from '@angular/core';
import { HttpResponse } from '@angular/common/http';
import { FormBuilder, Validators } from '@angular/forms';
import { MatDialog } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router } from '@angular/router';
import { BehaviorSubject, Observable, of } from 'rxjs';
import { catchError, finalize, map, shareReplay, switchMap, tap } from 'rxjs/operators';

import { AuthService } from '../../../../core/auth/auth.service';
import { CapaActionType, CapaSourceType } from '../../../capa/capa.types';
import { FiveWhysService } from '../../../five-whys/five-whys.service';
import { FiveWhysAnalysis } from '../../../five-whys/five-whys.types';
import { IshikawaService } from '../../../ishikawa/ishikawa.service';
import { IshikawaDiagramResponse } from '../../../ishikawa/ishikawa.types';
import { safeErrorMessage } from '../../../../core/http/error-message';
import { deferredView } from '../../../../core/rx/deferred-view';
import {
  NcEightDExportDialogComponent,
  NcEightDExportDialogData
} from '../nc-eightd-export-dialog/nc-eightd-export-dialog.component';
import { NcService } from '../../nc.service';
import { EightDDiscipline, EightDReport, EightDTable, NcCapaCaseRef, NcResponse } from '../../nc.types';

/** OWASP A03 — un identifiant malformé est refusé côté écran, avant tout appel. */
const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/**
 * Qui peut renseigner et émettre. Miroir exact de la liste posée côté serveur :
 * si les deux divergent, l'écran propose un geste que l'API refusera.
 */
const ROLES_ECRITURE = ['QUALITY_MANAGER', 'DIRECTOR_QUALITY', 'ADMIN_TENANT', 'SUPER_ADMIN'];

/**
 * Les trois disciplines qui parlent d'actions, et la nature qui leur correspond.
 *
 * <p>Le 8D nomme les gestes séparément : le D3 est l'endiguement qui protège le
 * client, le D5 l'action corrective qui supprime la cause, le D6 celle qui
 * empêche la récidive. Chaque discipline reçoit donc le tableau de SA nature, et
 * non le tableau complet répété trois fois — qui laisserait chercher, sous
 * chaque titre, les lignes concernées.
 *
 * <p>Le D3 garde en plus son champ de saisie : un endiguement est souvent décidé
 * avant qu'aucun dossier CAPA n'existe, et ce texte-là est le seul à figurer
 * dans le PDF. Le tableau montre les actions d'endiguement que le dossier porte
 * vraiment ; sans lui, une action de nature CONTAINMENT (ADR 0115) ne
 * s'affichait nulle part dans le rapport.
 */
const NATURES_PAR_DISCIPLINE: Readonly<Record<string, readonly CapaActionType[]>> = {
  D3: Object.freeze<CapaActionType[]>(['CONTAINMENT']),
  // Le D5 montre ce qui SUPPRIME LA CAUSE de l'ecart survenu, et rien d'autre.
  // L'endiguement n'y figure pas -- il a sa discipline, le D3 -- et la
  // prevention non plus : elle a la sienne, le D7. Elle y figurait, et chaque
  // action preventive se lisait donc DEUX FOIS, au D5 et au D7, comme si
  // l'ecart avait ete traite deux fois. La fiche de l'ecart, elle, faisait
  // deja cette separation : l'ecran et le rapport ne montraient pas le meme
  // dossier.
  D5: Object.freeze<CapaActionType[]>(['CORRECTIVE']),
  // LE D6 N'EST PAS UNE DISCIPLINE D'ACTIONS : c'est celle de la PREUVE --
  // releve, photo, procedure signee qui demontrent que le probleme a cesse
  // (ISO 9001 10.2). Il portait le tableau des actions preventives, qui est
  // le D7 : on ajoutait donc une action de prevention sous le titre
  // « Implementation and evidence », et rien n'y deposait une preuve.
  D7: Object.freeze<CapaActionType[]>(['PREVENTIVE'])
};

/**
 * Les dossiers CAPA que traite cet écart, du plus ancien au plus récent.
 *
 * <p>Repli sur {@code capaCaseId} quand le serveur ne renvoie pas encore la
 * liste : l'écran montre alors le dossier qu'il connaît plutôt que rien. Même
 * lecture que la fiche de l'écart, qui a corrigé le même défaut avant lui.
 */
function dossiersDe(nc: NcResponse): readonly NcCapaCaseRef[] {
  if (nc.capaCases?.length) {
    return nc.capaCases;
  }
  // Repli sans statut : le dossier connu, a defaut de savoir s'il est clos.
  return nc.capaCaseId ? [{ id: nc.capaCaseId }] : [];
}

/** Le tableau vide partagé des disciplines qui ne montrent pas d'actions. */
const AUCUNE_NATURE: readonly CapaActionType[] = Object.freeze<CapaActionType[]>([]);

/**
 * Le rapport 8D d'une non-conformité.
 *
 * <p>L'écran ne compose rien : les huit disciplines viennent du serveur, qui en
 * agrège cinq depuis la NC, les analyses de cause, la CAPA escaladée, le PFMEA et
 * les plans de surveillance. Seules trois se saisissent ici — l'équipe, la sécurisation,
 * la reconnaissance — parce que rien, dans la plateforme, ne sait y répondre.
 *
 * <p>Une discipline sans contenu est affichée avec la raison de son absence, jamais
 * comme un bloc vide : c'est ce qui distingue un 8D d'un formulaire à trous.
 */
@Component({
  selector: 'qos-nc-eightd',
  templateUrl: './nc-eightd.component.html',
  styleUrls: ['./nc-eightd.component.scss'],
  standalone: false
})
export class NcEightDComponent implements OnInit {

  report$!: Observable<EightDReport | null>;

  private readonly loadingState$ = new BehaviorSubject<boolean>(false);
  /** `deferredView` évite NG0100 : l'état est poussé depuis `tap`/`finalize`. */
  readonly loading$ = deferredView(this.loadingState$);
  private readonly errorState$ = new BehaviorSubject<string | null>(null);
  readonly error$ = deferredView(this.errorState$);
  readonly acting$ = new BehaviorSubject<boolean>(false);

  /**
   * Les trois disciplines saisies.
   *
   * <p>Formulaire réactif et non `ngModel` : c'est la convention du dépôt, et
   * `SharedModule` n'exporte que `ReactiveFormsModule`. La limite de 4000
   * caractères est celle de la colonne — la vérifier ici évite d'aller chercher
   * un 422 pour l'apprendre.
   */
  readonly form = this.fb.nonNullable.group({
    team: ['', [Validators.maxLength(4000)]],
    containment: ['', [Validators.maxLength(4000)]],
    recognition: ['', [Validators.maxLength(4000)]]
  });

  /** Vrai si l'utilisateur peut renseigner et émettre. */
  readonly editable: boolean;

  /**
   * Ce que le rapport montre VIVANT, à côté du texte agrégé.
   *
   * <p>Le 8D disait le D4 et le D5 en lignes de texte : on y lisait la cause
   * retenue et l'intitulé d'une action, sans voir le raisonnement qui mène à
   * l'une ni l'avancement de l'autre. Le texte reste ce que le PDF scellera —
   * il doit être une fonction pure de ce qui est stocké — mais l'écran, lui,
   * peut montrer les figures et le tableau, et laisser agir sur place.
   */
  readonly fiveWhys$ = new BehaviorSubject<FiveWhysAnalysis[]>([]);
  readonly ishikawa$ = new BehaviorSubject<IshikawaDiagramResponse[]>([]);
  /**
   * Le dossier CAPA de l'écart, s'il existe : le tableau n'a que son identifiant.
   *
   * <p>TROIS états, et non deux. {@code undefined} veut dire « on ne sait pas
   * encore » — le rapport et l'écart se chargent par deux requêtes distinctes,
   * et le rapport arrive le premier. Parti d'une liste vide, le gabarit
   * affirmait « aucun dossier CAPA sur cet écart » le temps que la seconde
   * réponde, dans les disciplines qui portent un tableau ; et si cette requête
   * échouait — l'erreur n'est qu'une trace de console — l'affirmation fausse
   * restait à l'écran pour de bon. On ne dit plus rien tant qu'on ne sait pas.
   */
  readonly capaCaseIds$ = new BehaviorSubject<readonly NcCapaCaseRef[] | undefined>(undefined);

  /**
   * Les identifiants seuls, pour le tableau d'actions.
   *
   * <p>Dérivé et non calculé dans le gabarit : le panneau relit ses dossiers par
   * le réseau dès que son entrée change d'IDENTITÉ, et un appel de méthode dans
   * le gabarit rendrait un tableau neuf à chaque passe de détection. Ici, un
   * tableau neuf par ÉMISSION, ce qui est exactement la bonne fréquence.
   */
  /**
   * L'écart à citer quand une discipline ouvre une CAPA de plus.
   *
   * <p>Un CHAMP, posé une fois l'écart lu, et non un appel de méthode dans le
   * gabarit : le panneau relit ses dossiers dès que son entrée change
   * d'identité, et un objet neuf à chaque passe de détection le ferait
   * requêter sans fin.
   */
  source?: { type: CapaSourceType; reference: string };


  readonly idsDesDossiers$: Observable<readonly string[]> =
    this.capaCaseIds$.pipe(map(dossiers => (dossiers ?? []).map(d => d.id)));

  /**
   * Les dossiers dont le D6 atteste l'effet : tous SAUF ceux qui n'endiguent.
   *
   * <p>La discipline s'appelle « Preuves des actions correctives ». Le dossier
   * d'endiguement y paraissait avec les autres, et on lui demandait une preuve
   * d'efficacité qu'il ne peut pas donner : bloquer un lot arrête l'effet et
   * laisse la cause entière (ISO 9001 §10.2). Son geste se lit au D3, qui est
   * sa place.
   *
   * <p>Un dossier de PRÉVENTIF SEUL en est écarté pour la même raison : sa
   * preuve atteste qu'une disposition a été prise AILLEURS, non que ce
   * problème-ci a cessé. Elle se dépose sur sa ligne, au D7, qui porte une
   * colonne pour cela.
   *
   * <p>`!== true` et non `=== false` : absent veut dire que le serveur n'a pas
   * répondu à la question, et on ne cache pas un dossier sur une supposition.
   */
  readonly dossiersAPreuve$: Observable<readonly NcCapaCaseRef[]> =
    this.capaCaseIds$.pipe(
      map(dossiers => (dossiers ?? [])
        .filter(d => d.containmentOnly !== true && d.preventiveOnly !== true)));

  /** Lu par le gabarit : la discipline sans dossier CAPA renvoie vers l'ecart. */
  ncId = '';
  /** `BehaviorSubject` et non `Subject` : la vue s'abonne après le premier tir. */
  private readonly reload$ = new BehaviorSubject<void>(undefined);

  constructor(
    private readonly fb: FormBuilder,
    private readonly svc: NcService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
    private readonly snack: MatSnackBar,
    private readonly dialog: MatDialog,
    private readonly fiveWhys: FiveWhysService,
    private readonly ishikawa: IshikawaService,
    private readonly auth: AuthService
  ) {
    this.editable = auth.hasAnyRole(ROLES_ECRITURE);
  }

  ngOnInit(): void {
    const brut = this.route.snapshot.paramMap.get('id') ?? '';
    if (!UUID_RE.test(brut) && !this.isMockId(brut)) {
      this.snack.open(
        $localize`:@@common.invalid-id:Identifiant invalide.`,
        $localize`:@@common.ok:OK`, { duration: 3000 });
      this.router.navigate(['/nc']);
      return;
    }
    this.ncId = brut;
    this.report$ = this.reload$.pipe(
      tap(() => { this.errorState$.next(null); this.loadingState$.next(true); }),
      switchMap(() => this.svc.getEightDReport(this.ncId).pipe(
        tap(rapport => this.reprendreSaisies(rapport)),
        catchError(err => {
          this.errorState$.next(safeErrorMessage(
            err, $localize`:@@nc.8d.load-failed:Rapport 8D indisponible.`));
          return of(null);
        }),
        finalize(() => this.loadingState$.next(false))
      )),
      shareReplay({ bufferSize: 1, refCount: true })
    );
    this.reload$.next();
    this.chargerAnalyses();
    this.chargerDossierCapa();
  }

  /**
   * Charge les figures d'analyse de cause (D4).
   *
   * <p>Chargement non bloquant, et panne silencieuse : le rapport reste lisible
   * si l'une des deux méthodes est indisponible — son texte agrégé, lui, est
   * déjà là.
   */
  private chargerAnalyses(): void {
    this.fiveWhys.listForNc(this.ncId).subscribe({
      next: chaines => this.fiveWhys$.next(chaines),
      // eslint-disable-next-line no-console
      error: err => console.warn('[nc-8d] five-whys listForNc failed', err?.status)
    });
    this.ishikawa.listForNc(this.ncId).subscribe({
      next: diagrammes => this.ishikawa$.next(diagrammes),
      // eslint-disable-next-line no-console
      error: err => console.warn('[nc-8d] ishikawa listForNc failed', err?.status)
    });
  }

  /**
   * Les identifiants des dossiers CAPA de l'écart : les tableaux chargent le reste.
   *
   * <p>TOUS, et non le seul que porte {@code capaCaseId}. Un second dossier
   * ouvert depuis la liste CAPA en citant la référence de l'écart ne remplace
   * pas ce lien (ADR 0121) : ses actions n'apparaissaient donc nulle part dans
   * le rapport, alors que le document émis, lui, les porte — et que la clôture
   * de l'écart les attend. L'écran et le PDF lisaient deux ensembles différents
   * pour le même écart.
   */
  private chargerDossierCapa(): void {
    this.svc.getNc(this.ncId).subscribe({
      next: nc => {
        this.capaCaseIds$.next(dossiersDe(nc));
        this.noteDAnalyse$.next(nc.causeAnalysisComment ?? null);
        this.source = nc.reference
          ? {
              type: nc.origin === 'EXTERNAL' ? 'EXTERNAL_NON_CONFORMITY' : 'NON_CONFORMITY',
              reference: nc.reference
            }
          : undefined;
      },
      // On laisse `undefined` : l'écart n'a pas répondu, donc on ne SAIT pas
      // s'il porte un dossier. Écrire une liste vide reviendrait à affirmer
      // qu'il n'en a pas — l'écran dirait à l'auditeur qu'aucune action n'est
      // décidée alors qu'on a seulement échoué à le lire.
      // eslint-disable-next-line no-console
      error: err => console.warn('[nc-8d] getNc failed', err?.status)
    });
  }

  /**
   * La note libre de l'analyse des causes, telle qu'elle est AUJOURD'HUI.
   *
   * <p>Elle est dans le texte agrégé, donc dans le document émis. Mais l'écran
   * masque tout le texte du D4 dès qu'une figure est chargée — parce que la
   * figure redit la cause retenue —, et la note, elle, n'est dite par aucune
   * figure : masquée avec le reste, elle n'aurait plus paru nulle part à
   * l'écran tout en figurant dans le PDF. Elle se lit donc à côté des schémas,
   * au même titre qu'eux : l'état actuel du dossier.
   */
  readonly noteDAnalyse$ = new BehaviorSubject<string | null>(null);

  /** La nature d'action que cette discipline montre, ou null si elle n'en montre pas. */
  natureDe(code: string): CapaActionType | null {
    return NATURES_PAR_DISCIPLINE[code]?.[0] ?? null;
  }

  /**
   * Les natures à passer au tableau : une seule, celle de la discipline.
   *
   * <p>Le tableau renvoyé est TOUJOURS LE MÊME OBJET pour une discipline donnée.
   * Un `[natures]="naturesDe(code)"` qui fabriquerait un tableau neuf à chaque
   * appel changerait l'entrée à chaque passe de détection : le panneau relirait
   * le dossier CAPA par le réseau à chaque passe, et sa réponse déclencherait la
   * passe suivante — une requête en boucle pour un écran immobile.
   */
  naturesDe(code: string): readonly CapaActionType[] {
    return NATURES_PAR_DISCIPLINE[code] ?? AUCUNE_NATURE;
  }

  /**
   * Vrai pour les disciplines dont le tableau montre la colonne « Preuve ».
   *
   * <p>Le D3 et le D7 l'ont, le D5 ne l'a pas, et c'est deliberé : la piece
   * d'une action atteste que CE geste-la a ete fait -- un endiguement qu'on
   * montre, une barriere qu'on installe. Le D5 supprime la cause, et ce qu'il
   * a a demontrer n'est pas « l'action a ete faite » mais « le probleme a
   * cesse » : cela se prouve au D6, sur le dossier.
   *
   * <p>Le rapport ne posait pas cette entree et montrait donc la colonne aux
   * TROIS disciplines, quand la fiche ne la montrait qu'au D3 : deux ecrans du
   * meme dossier ne disaient pas la meme chose.
   */
  montreLaColonnePreuve(code: string): boolean {
    return code !== 'D5';
  }

  /** Vrai pour les disciplines qui portent un tableau d'actions. */
  montreLesActions(code: string): boolean {
    return this.naturesDe(code).length > 0;
  }

  /**
   * Vrai pour la discipline qui porte les PREUVES du dossier.
   *
   * <p>Une seule, le D6. Les pieces des actions, elles, restent sur leur ligne
   * au D3 et au D7 : une piece d'action atteste que CE geste-la a ete fait, une
   * preuve du dossier demontre que le probleme a cesse. La fiche de l'ecart
   * fait deja cette difference ; le rapport ne la faisait pas, et ne deposait
   * rien.
   */
  montreLesPreuves(code: string): boolean {
    return code === 'D6';
  }

  /**
   * Vrai quand ce qui est MONTRÉ tient lieu, à l'écran, du texte agrégé.
   *
   * <p>Deux disciplines sont dans ce cas, et pour la même raison : on y lisait
   * deux fois le même fait, dont une inerte.
   *
   * <p>Le D5 énumérait le dossier et ses actions en lignes de phrase, juste
   * au-dessus du tableau qui porte ces mêmes actions — avec leur nature, leur
   * porteur, leur échéance, leur avancement, leur preuve — et qui, lui, se
   * manœuvre. Le D4 annonçait la cause retenue en une ligne, juste au-dessus
   * du schéma qui montre comment on y est arrivé et qui la porte déjà dans sa
   * dernière case. Dans les deux cas le texte ne disait rien de plus, et il
   * passait en premier.
   *
   * <p>Le D4 ne se tait que s'il a quelque chose à montrer. Sans schéma de
   * cause — ni 5 pourquoi, ni Ishikawa — sa ligne de texte est la seule chose
   * qu'on sache de la cause racine, et la masquer laisserait la discipline
   * muette sur la question même qu'elle pose.
   *
   * <p>Le document émis, lui, garde tout ce texte : le PDF n'a ni tableau ni
   * schéma, et c'est ce texte-là qui est figé, signé et ancré à l'émission.
   */
  montreAuLieuDeDire(code: string): boolean {
    if (code === 'D5') {
      return true;
    }
    return this.estCauseRacine(code) && this.aUneFigureDeCause();
  }

  /**
   * Vrai si au moins une figure d'analyse de cause est chargée.
   *
   * <p>Lecture synchrone de l'état des deux flux, et non un troisième flux
   * dérivé : le gabarit appelle cette méthode pendant la détection de
   * changement, où un `| async` de plus rouvrirait un abonnement par
   * discipline rendue. Les deux sources sont des `BehaviorSubject` — leur
   * valeur courante est toujours définie, même avant la première réponse.
   */
  aUneFigureDeCause(): boolean {
    return this.fiveWhys$.value.length > 0 || this.ishikawa$.value.length > 0;
  }

  /**
   * Les lignes du texte agrégé qui restent à lire à l'écran.
   *
   * <p>Tout ou rien, par discipline. Une coupure au milieu du texte
   * demanderait de reconnaître, dans une chaîne, ce que l'assembleur a écrit —
   * un couplage de forme entre un service Java et un gabarit, qui se casse en
   * silence le jour où la phrase change.
   */
  /**
   * Les tableaux que l'ÉCRAN rend lui-même, parmi ceux de la discipline.
   *
   * <p>Ceux du D1 : l'équipe, que rien d'autre ne montre ici. Les tableaux
   * d'ACTIONS du D3, du D5 et du D7 sont écartés — le panneau juste en dessous
   * porte les mêmes actions et, lui, se manœuvre ; les rendre ici les
   * afficherait deux fois, dont une morte.
   */
  tableauxFiges(discipline: EightDDiscipline): EightDTable[] {
    if (this.montreLesActions(discipline.code)) {
      return [];
    }
    return discipline.tables ?? [];
  }

  lignesVisibles(discipline: EightDDiscipline): string[] {
    return this.montreAuLieuDeDire(discipline.code) ? [] : discipline.lines;
  }

  /** Vrai pour la discipline qui porte l'analyse de cause. */
  estCauseRacine(code: string): boolean {
    return code === 'D4';
  }

  /**
   * Relit le rapport.
   *
   * <p>Public : le tableau d'actions, qui en fait avancer une sans quitter le
   * rapport, annonce ses changements -- et le texte agrégé des disciplines en
   * dépend. Un rapport émis ne bougera pas pour autant : son contenu est figé.
   */
  reload(): void {
    this.reload$.next();
  }

  /** Retour à la fiche de la non-conformité, d'où l'on vient. */
  retour(): void {
    this.router.navigate(['/nc', this.ncId]);
  }

  /** Un rapport émis est scellé : le formulaire se ferme. */
  saisieOuverte(rapport: EightDReport): boolean {
    return this.editable && rapport.status === 'DRAFT';
  }

  enregistrer(): void {
    if (this.acting$.value || this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.acting$.next(true);
    const saisies = this.form.getRawValue();
    // ON RENVOIE CE QU'ON N'AFFICHE PLUS. L'équipe et l'endiguement avaient leur
    // champ dans le rapport ; ils viennent désormais de la fiche et du dossier
    // CAPA, mais un brouillon d'avant peut en porter le texte. Taire ces deux
    // valeurs à l'enregistrement les effacerait au premier mot ajouté au D8.
    this.svc.saveEightDReport(this.ncId, {
      team: saisies.team,
      containment: saisies.containment,
      recognition: saisies.recognition
    }).pipe(finalize(() => this.acting$.next(false))).subscribe({
      next: () => {
        this.snack.open(
          $localize`:@@nc.8d.saved:Rapport 8D enregistré.`,
          $localize`:@@common.ok:OK`, { duration: 3000 });
        this.reload$.next();
      },
      error: err => this.echec(err, $localize`:@@nc.8d.save-failed:Enregistrement impossible.`)
    });
  }

  /**
   * Émet le rapport, puis remet le document scellé.
   *
   * <p>Le geste est à sens unique — le contenu est figé, signé et ancré — et
   * c'est la fenêtre d'export qui le dit, avant le choix. UNE SEULE MISE EN
   * GARDE : la confirmation posée ici en faisait une seconde, sur un geste que
   * l'utilisateur venait d'énoncer, et deux fenêtres d'affilée se répondent au
   * lieu de se lire. Le serveur, lui, garde l'autorité : il refuse une
   * deuxième émission.
   *
   * <p>N'est atteint que par la version finale de l'export, qui n'est proposée
   * qu'à qui peut écrire et sur un rapport émissible.
   */
  emettre(rapport: EightDReport): void {
    if (this.acting$.value) { return; }
    this.acting$.next(true);
    this.svc.issueEightDReport(this.ncId)
      .pipe(finalize(() => this.acting$.next(false)))
      .subscribe({
        next: () => {
          this.snack.open(
            $localize`:@@nc.8d.issued:Rapport 8D émis, signé et ancré.`,
            $localize`:@@common.ok:OK`, { duration: 4000 });
          this.reload$.next();
          // ON A DEMANDÉ UN DOCUMENT, PAS UN CHANGEMENT D'ÉTAT. L'émission
          // était un geste à part, et sortir le PDF demandait un second clic
          // sur un bouton qui venait de changer de sens. Elle est désormais la
          // VERSION FINALE de l'export : le document scellé suit le sceau.
          //
          // LE VERROU SE LÈVE AVANT, et c'est la condition pour que le
          // document parte : `remettre` a le sien, et deux verrous en série ne
          // laissent jamais passer le second — `finalize` ne libère celui-ci
          // qu'au démontage du flux, donc après cette ligne. L'émission
          // réussissait alors sans qu'aucun fichier n'arrive.
          this.acting$.next(false);
          this.telecharger();
        },
        error: err => {
          if (this.secondFacteurExige(err)) { this.demanderLeSecondFacteur(); return; }
          this.echec(err, $localize`:@@nc.8d.issue-failed:Émission impossible.`);
        }
      });
  }

  /**
   * Le serveur a refusé faute de second facteur.
   *
   * <p>Le refus se reconnaît à son TYPE, pas au seul code 403 : un manque de
   * droit répond lui aussi 403, et proposer un code à usage unique à qui n'a
   * pas le droit d'émettre l'enverrait recommencer pour rien.
   */
  private secondFacteurExige(err: unknown): boolean {
    const refus = err as { status?: number; error?: { type?: string } };
    return refus?.status === 403
      && refus?.error?.type === 'https://qualitos.io/errors/step-up-required';
  }

  /**
   * REDEMANDE LE PALIER, SANS DÉCONNECTER.
   *
   * <p>Une connexion ordinaire vaut le palier simple, MÊME si un code a été
   * saisi à l'ouverture de session : le palier fort ne s'obtient qu'en le
   * DEMANDANT. Sans ce chemin, la version finale restait hors d'atteinte depuis
   * cet écran quoi que l'on fasse à la connexion, et le message générique
   * « Émission impossible » ne disait pas le geste qui débloque.
   *
   * <p>Le retour pointe le rapport lui-même : on revient là où l'on a cliqué,
   * pas sur un écran d'accueil qu'il faudrait reparcourir.
   */
  private demanderLeSecondFacteur(): void {
    const ref = this.snack.open(
      $localize`:@@nc.8d.step-up:L'émission du rapport exige votre code à usage unique.`,
      $localize`:@@stepup.reauthenticate:Se réauthentifier`,
      { duration: 10000 });
    ref.onAction().subscribe(() => {
      if (!this.auth.stepUp(`/nc/${this.ncId}/8d`)) {
        this.snack.open(
          $localize`:@@stepup.unavailable:Second facteur indisponible sur cet environnement.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
      }
    });
  }

  /**
   * Exporte le rapport : le PDF signé et ancré.
   *
   * <p>Un brouillon n'a pas de PDF, et c'est voulu : le document n'existe qu'une
   * fois le contenu FIGÉ, sans quoi deux exports du même rapport ne diraient pas
   * la même chose. Plutôt que de masquer le bouton — ce qui laisse croire que
   * l'export n'existe pas —, on l'affiche toujours et on explique ce qu'il
   * manque, en proposant le geste qui débloque.
   *
   * <p>ET QUAND MÊME L'ÉMISSION EST REFUSÉE, on le dit au lieu de la proposer.
   * Un rapport n'est émissible qu'une fois l'écart clos : sur un écart encore
   * ouvert, le bouton proposait « Émettre », l'appel partait, le serveur le
   * repoussait, et l'écran restait en brouillon sans un mot. Le geste qui
   * débloque n'est pas ici, il est sur la fiche — on y conduit.
   */
  exporter(rapport: EightDReport): void {
    if (this.acting$.value) { return; }
    // LE RAPPORT ÉMIS N'A PLUS QU'UNE SORTIE. Son contenu est figé : le
    // brouillon n'aurait rien d'autre à montrer que le document scellé, et
    // poser la question ferait croire qu'il reste un choix.
    if (rapport.status === 'ISSUED') {
      this.telecharger();
      return;
    }
    const donnees: NcEightDExportDialogData = {
      reference: rapport.ncReference,
      // La version finale porte l'émission, et le serveur ne l'accorde qu'une
      // fois l'écart clos : c'est la clôture qui arrête le contenu. La sortie
      // reste VISIBLE et éteinte, avec son motif — la masquer laisserait
      // croire qu'elle n'existe pas, et la proposer enverrait dans le mur.
      finaleDisponible: this.editable && rapport.issuable === true,
      partiel: rapport.partial === true
    };
    this.dialog.open(NcEightDExportDialogComponent, {
      data: donnees, panelClass: 'qos-dialog-panel', autoFocus: false, restoreFocus: true
    }).afterClosed().subscribe(choix => {
      if (choix === 'BROUILLON') {
        this.enregistrerEnPdf();
      } else if (choix === 'FINALE') {
        this.emettre(rapport);
      }
    });
  }

  /**
   * Enregistre le rapport EN L'ÉTAT, sans l'émettre.
   *
   * <p>Préparer un 8D et ne pouvoir le relire qu'à l'écran obligeait à
   * l'émettre pour le voir sur papier — donc à le figer, le signer et l'ancrer
   * avant de l'avoir relu, et avant de l'avoir fait relire. Ce document-ci
   * s'annonce brouillon, en tête comme en pied.
   */
  enregistrerEnPdf(): void {
    this.remettre(this.svc.downloadEightDDraftPdf(this.ncId), 'rapport-8d-brouillon.pdf');
  }

  /** Télécharge le PDF signé, sous le nom que le serveur propose. */
  telecharger(): void {
    this.remettre(this.svc.downloadEightDPdf(this.ncId), 'rapport-8d.pdf');
  }

  /**
   * Remet un document au navigateur, quel qu'il soit.
   *
   * <p>Le téléchargement du brouillon et celui du document scellé ne diffèrent
   * que par leur route : écrire deux fois la lecture du blob, le nom de
   * fichier et le traitement d'échec les aurait laissés diverger.
   */
  private remettre(flux: Observable<HttpResponse<Blob>>, defaut: string): void {
    if (this.acting$.value) { return; }
    this.acting$.next(true);
    flux
      .pipe(finalize(() => this.acting$.next(false)))
      .subscribe({
        next: reponse => {
          const blob = reponse.body;
          if (!blob) {
            this.snack.open(
              $localize`:@@nc.8d.download-failed:Téléchargement impossible.`,
              $localize`:@@common.ok:OK`, { duration: 4000 });
            return;
          }
          this.enregistrerSous(blob, this.nomDeFichier(reponse) ?? defaut);
        },
        error: err => this.echec(err, $localize`:@@nc.8d.download-failed:Téléchargement impossible.`)
      });
  }

  /** Le nom proposé par le serveur, lu dans `Content-Disposition`. */
  private nomDeFichier(reponse: HttpResponse<Blob>): string | null {
    const entete = reponse.headers.get('Content-Disposition');
    if (!entete) { return null; }
    const trouve = /filename\*?=(?:UTF-8'')?"?([^";]+)"?/i.exec(entete);
    return trouve ? decodeURIComponent(trouve[1]) : null;
  }

  private enregistrerSous(blob: Blob, nom: string): void {
    const url = URL.createObjectURL(blob);
    const lien = document.createElement('a');
    lien.href = url;
    lien.download = nom;
    lien.click();
    URL.revokeObjectURL(url);
  }

  /**
   * Aligne les trois champs sur ce que le serveur a retenu.
   *
   * <p>Appelé à chaque (re)lecture du rapport : après un enregistrement, c'est la
   * valeur NORMALISÉE par le serveur qui revient — les espaces en trop ont disparu,
   * une saisie vide est devenue nulle. Réafficher la frappe d'origine laisserait
   * croire que ce qui est stocké en diffère.
   */
  private reprendreSaisies(rapport: EightDReport): void {
    this.form.setValue({
      team: rapport.team ?? '',
      containment: rapport.containment ?? '',
      recognition: rapport.recognition ?? ''
    });
    if (rapport.status === 'ISSUED' || !this.editable) {
      // Un rapport scellé ne se saisit plus, et un lecteur sans habilitation ne
      // doit pas croire qu'il peut écrire : le formulaire se ferme dans les deux cas.
      this.form.disable({ emitEvent: false });
    }
  }

  private echec(err: unknown, defaut: string): void {
    this.snack.open(safeErrorMessage(err, defaut),
      $localize`:@@common.ok:OK`, { duration: 4000 });
  }

  private isMockId(valeur: string): boolean {
    return /^nc-[a-z0-9-]{1,64}$/i.test(valeur);
  }
}
