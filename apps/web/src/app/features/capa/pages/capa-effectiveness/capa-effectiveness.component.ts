import { Component, OnInit, ViewChild } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute } from '@angular/router';

import { safeErrorMessage } from '../../../../core/http/error-message';
import {
  CapaEvaluationBoardComponent
} from '../../components/capa-evaluation-board/capa-evaluation-board.component';
import { CapaService } from '../../capa.service';
import {
  CapaEffectivenessRow,
  CapaEffectivenessSummary,
  RecurrenceMeasureRow,
  RecurrenceMeasureSummary
} from '../../capa.types';

/**
 * L'efficacité mesurée des CAPA closes.
 *
 * <p>Le dossier CAPA porte déjà une case « efficacité vérifiée » : c'est une
 * opinion, datée du jour de la clôture, portée par la personne qui a mené
 * l'action. Cet écran fait répondre le terrain, et il répond plus tard.
 *
 * <p>Il montre donc les deux côte à côte. L'écart entre ce qui a été déclaré et
 * ce qui s'est produit est l'information que personne n'a aujourd'hui — et c'est
 * le premier chiffre qu'un auditeur cherchera.
 */
@Component({
  selector: 'qos-capa-effectiveness',
  templateUrl: './capa-effectiveness.component.html',
  styleUrls: ['./capa-effectiveness.component.scss'],
  standalone: false
})
export class CapaEffectivenessComponent implements OnInit {

  readonly columns = ['title', 'closedAt', 'recurrence', 'rate', 'declared'];

  /**
   * LES COLONNES DE LA MESURE PAR RÉCIDIVE, dans l'ordre de la spécification.
   *
   * <p>« Avant » et « après » sont RASSEMBLÉES en une colonne, comme la
   * spécification l'autorise : les deux cases disaient la même chose deux fois,
   * et une ligne qui n'a aucune récidive affichait alors deux cases vides côte
   * à côte sans qu'on sache laquelle lire.
   */
  /**
   * L'ORDRE DES COLONNES EST CELUI DU PPT, releve a la position des formes de
   * la diapositive 4 : CAPA, l'ecart externe d'origine et son titre, les
   * ecarts recidivants, la date de cloture, le compte, la recidive avant
   * cloture, la recidive apres cloture, la confirmation.
   *
   * <p>Il ne se deduit PAS de l'ordre du texte extrait du fichier : celui-ci
   * suit l'ordre interne des formes, qui ne dit rien de leur place a l'ecran.
   * S'y fier faisait commencer le tableau par la date, la ou la specification
   * commence par le dossier dont on parle.
   *
   * <p>« Avant » et « apres » sont DEUX colonnes. Le PPT permet de les reunir,
   * et les enumere separement ; l'ordre demande est le sien.
   */
  readonly recurrenceColumns = ['capa', 'sourceNc', 'recurrences', 'closedAt',
    'count', 'before', 'after', 'confirm'];
  readonly windows = [3, 6, 12];

  summary?: CapaEffectivenessSummary;

  /** La mesure par récidive ; chargée à la première visite de son onglet. */
  recurrence?: RecurrenceMeasureSummary;
  recurrenceLoading = false;

  /** Le dossier dont la réponse est en cours d'envoi, pour ne pas la doubler. */
  confirming?: string;

  /**
   * LE TABLEAU DES ÉVALUATIONS, pour le faire relire après une réponse.
   *
   * <p>Il charge sa propre liste une seule fois, à son `ngOnInit`. Sans ce
   * renvoi, l'onglet voisin gardait l'état d'avant la réponse : la même CAPA
   * s'y lisait « efficace » pendant qu'ici elle venait d'être démentie, et
   * c'est le genre d'écart qui fait perdre confiance aux deux écrans.
   */
  @ViewChild(CapaEvaluationBoardComponent) board?: CapaEvaluationBoardComponent;
  months = 6;
  loading = false;

  /**
   * L'onglet affiché. 0 = les évaluations, 1 = la mesure par récidive.
   *
   * <p>Les évaluations d'abord parce que c'est l'onglet où l'on AGIT : il porte
   * la liste de ce qui attend un jugement. La mesure, elle, se consulte.
   */
  tab = 0;

  /**
   * Le dossier nommé par `?capa=<id>` — le renvoi de la fiche CAPA l'y met.
   * On arrive alors directement sur l'onglet des évaluations, dossier ouvert et
   * fenêtre de jugement déployée : c'est ce que le lecteur venait faire.
   */
  focusCapaId?: string;

  constructor(
    private readonly service: CapaService,
    private readonly snack: MatSnackBar,
    private readonly route: ActivatedRoute
  ) {}

  ngOnInit(): void {
    const demande = this.route.snapshot.queryParamMap.get('capa');
    if (demande) {
      this.focusCapaId = demande;
      this.tab = 0;
    }
    this.reload();
  }

  reload(): void {
    // `loading` est un champ simple, posé AVANT l'abonnement : avec un flux
    // synchrone, une micro-tâche le rallumerait sur un tableau déjà chargé.
    this.loading = true;
    this.service.effectiveness(this.months).subscribe({
      next: summary => {
        this.summary = summary;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
        this.snack.open(
          $localize`:@@capa.effectiveness.failed:Impossible de charger l'efficacité des CAPA.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
      }
    });
  }

  /**
   * L'onglet de la mesure se charge quand on y va, et non à l'ouverture.
   *
   * <p>Deux requêtes au chargement pour un onglet qu'on ne regarde pas est un
   * coût payé par tout le monde ; la mesure, elle, se consulte.
   */
  onTabChange(index: number): void {
    this.tab = index;
    if (index === 1 && !this.recurrence && !this.recurrenceLoading) {
      this.loadRecurrence();
    }
  }

  loadRecurrence(): void {
    this.recurrenceLoading = true;
    this.service.recurrenceMeasure().subscribe({
      next: summary => {
        this.recurrence = summary;
        this.recurrenceLoading = false;
      },
      error: () => {
        this.recurrenceLoading = false;
        this.snack.open(
          $localize`:@@capa.recurrence.load-failed:Impossible de charger la mesure par récidive.`,
          $localize`:@@common.ok:OK`, { duration: 4000 });
      }
    });
  }

  /**
   * Répond à la question d'efficacité depuis le tableau.
   *
   * <p>Le serveur recalcule les preuves et REFUSE la réponse que les récidives
   * ne permettent pas. Son refus s'affiche tel quel : il dit de quel côté de la
   * clôture la récidive est née, et c'est ce que le lecteur a besoin de savoir.
   */
  confirmEffectiveness(row: RecurrenceMeasureRow, effective: boolean): void {
    if (this.confirming) {
      return;
    }
    this.confirming = row.capaId;
    this.service.confirmRecurrenceEffectiveness(row.capaId, effective).subscribe({
      next: () => {
        this.confirming = undefined;
        this.snack.open(
          $localize`:@@capa.recurrence.confirmed:Efficacité enregistrée.`,
          $localize`:@@common.ok:OK`, { duration: 3000 });
        // La reponse change l'onglet des evaluations autant que celui-ci : les
        // deux se relisent, sinon l'un montrerait l'etat d'avant.
        this.recurrence = undefined;
        this.loadRecurrence();
        this.reload();
        this.board?.reload();
      },
      error: err => {
        this.confirming = undefined;
        this.snack.open(
          safeErrorMessage(err,
            $localize`:@@capa.recurrence.confirm-failed:Cette réponse a été refusée.`),
          $localize`:@@common.ok:OK`, { duration: 6000 });
      }
    });
  }

  /**
   * La ligne de la mesure sur fenêtre pour ce dossier, si elle existe.
   *
   * <p>Les deux lectures ne couvrent pas le même périmètre : la mesure sur
   * fenêtre ne retient que les dossiers clos depuis assez longtemps, la mesure
   * par récidive tous ceux qu'on a déclarés efficaces. Un dossier absent de la
   * première n'est pas une anomalie, et la cellule se tait alors.
   */
  mesuree(capaId: string): CapaEffectivenessRow | undefined {
    return this.summary?.rows.find(r => r.capaId === capaId);
  }

  /**
   * Cette réponse est-elle celle qui est portée aujourd'hui ?
   *
   * <p>Le périmètre du tableau est celui des dossiers répondus « oui » : la case
   * « oui » est donc cochée, et « non » ne l'est jamais — y répondre est
   * précisément ce qui fait sortir le dossier du périmètre.
   */
  confirmed(row: RecurrenceMeasureRow, effective: boolean): boolean {
    return effective && this.confirming !== row.capaId;
  }

  changeWindow(months: number): void {
    if (months === this.months) return;
    this.months = months;
    this.reload();
  }

  /**
   * Mois observés, arrondis à l'entier. « 2 mois sur 6 » se lit ; « 1,97 » non,
   * et la précision serait fausse de toute façon — la fenêtre compte des jours.
   */
  observedMonths(row: CapaEffectivenessRow): number {
    return Math.round(row.daysObserved / 30);
  }

  windowMonths(row: CapaEffectivenessRow): number {
    return Math.round(row.daysInWindow / 30);
  }

  /**
   * Vrai quand le responsable avait déclaré l'action efficace et que le terrain
   * le dément. C'est la ligne qu'on vient chercher sur cet écran.
   */
  contradicted(row: CapaEffectivenessRow): boolean {
    return row.declaredEffective === true && row.status === 'MEASURED' && row.ratePercent === 0;
  }

  rateClass(row: CapaEffectivenessRow): string {
    // `== null` ET NON `=== undefined` : le serveur rend un `Integer`, donc un
    // JSON `null` quand le taux n'est pas mesurable. Les deux comparaisons qui
    // suivent etaient alors fausses toutes les deux, et la methode retombait
    // sur « rate-poor » : l'ecran annoncait EN ROUGE une mauvaise efficacite
    // pour des dossiers dont on ne sait simplement rien.
    if (row.ratePercent == null) return 'rate-unknown';
    if (row.ratePercent >= 70) return 'rate-good';
    if (row.ratePercent >= 30) return 'rate-fair';
    return 'rate-poor';
  }
}
