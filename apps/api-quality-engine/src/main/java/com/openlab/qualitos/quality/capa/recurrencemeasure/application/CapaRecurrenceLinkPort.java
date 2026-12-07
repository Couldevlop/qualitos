package com.openlab.qualitos.quality.capa.recurrencemeasure.application;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Les écarts déclarés RÉCIDIVES des écarts d'origine des CAPA.
 *
 * <p>La lecture est EN UN SEUL APPEL pour tout le tableau : une requête par
 * ligne aurait fait une centaine d'allers-retours sur un registre ordinaire, et
 * c'est le chemin chaud de cet écran (§22 #8).
 */
public interface CapaRecurrenceLinkPort {

    /**
     * @param scope la portée du lecteur : une récidive déclarée par un collègue
     *              nommerait sinon un écart que ce lecteur n'a pas le droit de
     *              voir, dans un tableau où il n'est pas allé le chercher.
     */
    List<RecurrentNc> recurrencesOf(UUID tenantId, Collection<UUID> sourceNcIds,
                                    ReaderScope scope);

    /**
     * @param sourceNcId     l'écart d'origine, celui de la CAPA
     * @param manufacturedOn le jour où le produit de la récidive a été fabriqué ;
     *                       {@code null} quand il n'a pas été saisi — la
     *                       récidive ne se situe alors pas, et aucune réponse
     *                       n'est imposée de son fait.
     */
    record RecurrentNc(UUID sourceNcId, UUID ncId, String reference, String title,
                       LocalDate manufacturedOn) {
    }
}
