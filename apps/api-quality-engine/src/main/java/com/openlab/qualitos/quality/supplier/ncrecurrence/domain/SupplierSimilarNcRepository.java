package com.openlab.qualitos.quality.supplier.ncrecurrence.domain;

import java.util.List;
import java.util.UUID;

/**
 * Port — les écarts fournisseur antérieurs de même classement.
 *
 * <p>Déclaré ici, par celui qui s'en sert, et réalisé dans
 * {@code infrastructure} (§18.3 #3).
 */
public interface SupplierSimilarNcRepository {

    /**
     * Les écarts du client qui répondent à ce classement, du plus récent au plus
     * ancien, au plus {@code limit}.
     *
     * @param excluded l'écart en cours de modification, à ne pas se proposer à
     *                 lui-même ; {@code null} à la création, où il n'existe pas
     *                 encore.
     */
    List<SimilarSupplierNc> findSimilar(UUID tenantId, SupplierRecurrenceLookup lookup,
                                        UUID excluded, int limit);
}
