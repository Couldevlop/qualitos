package com.openlab.qualitos.quality.capa.recurrencemeasure.application;

import com.openlab.qualitos.quality.capa.recurrencemeasure.domain.RecurrenceTiming;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Ce que l'écran « mesure par récidive » montre, et rien de plus. */
public final class RecurrenceMeasureDto {

    private RecurrenceMeasureDto() {
    }

    /** Un écart récidivant, nommé par sa référence et situé par sa fabrication. */
    public record RecurrentRow(UUID ncId, String reference, String title,
                               LocalDate manufacturedOn, RecurrenceTiming timing) {
    }

    /**
     * Une ligne du tableau.
     *
     * @param timings          les situations relevées — avant, après, ou les
     *                         deux. Calculées par le domaine et publiées, et non
     *                         recalculées à l'écran : le jour où la règle change,
     *                         deux réponses existeraient, dont une fausse.
     * @param answerableYes    « oui » est-il recevable
     * @param answerableNo     « non » est-il recevable
     * @param recurrenceCount  les récidives REÇUES du même type : les écarts
     *                         reconnus, l'écart courant compris.
     */
    public record Row(UUID capaId, String title, String status,
                      Instant closedAt,
                      UUID sourceNcId, String sourceNcReference, String sourceNcTitle,
                      List<RecurrentRow> recurrences, int recurrenceCount,
                      List<RecurrenceTiming> timings,
                      boolean recurrenceBeforeClosure, boolean recurrenceAfterClosure,
                      /**
                       * Le statut du dossier permet-il d'ENREGISTRER un verdict ?
                       *
                       * <p>La fenêtre des évaluations n'accepte la réponse que
                       * sur un dossier résolu ou clos. La spécification demande
                       * en revanche de LISTER tous les statuts : un dossier
                       * encore en cours peut porter un « oui » qu'une récidive
                       * dément, et c'est ce cas-là qui est le plus frais. Les
                       * deux tiennent ensemble si la ligne paraît et dit que la
                       * réponse ne peut pas encore être posée.
                       */
                      boolean recordable,
                      boolean answerableYes, boolean answerableNo) {
    }

    public record Summary(int total, int withRecurrenceAfterClosure, List<Row> rows) {
    }
}
