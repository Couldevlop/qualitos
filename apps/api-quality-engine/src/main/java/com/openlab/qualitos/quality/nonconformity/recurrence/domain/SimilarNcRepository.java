package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import java.util.List;
import java.util.UUID;

/**
 * Port — les écarts antérieurs de même classement.
 *
 * <p>Déclaré ici, par celui qui s'en sert, et réalisé dans {@code infrastructure}
 * (§18.3 #3).
 */
public interface SimilarNcRepository {

    /**
     * Les écarts du client qui répondent à ce classement, du plus récent au plus
     * ancien, au plus {@code limit}.
     *
     * @param excluded l'écart en cours de modification, à ne pas se proposer
     *                 à lui-même ; {@code null} à la création, où il n'existe pas
     *                 encore.
     * @param scope    ce que le lecteur a le droit de voir : la restriction entre
     *                 dans la REQUÊTE, et non dans un filtre posé après coup.
     */
    List<SimilarNc> findSimilar(UUID tenantId, RecurrenceLookup lookup, UUID excluded,
                                ReaderScope scope, int limit);
}
