package com.openlab.qualitos.quality.supplier.export.application;

import com.openlab.qualitos.quality.supplier.export.domain.SupplierNcExportRow;

import java.util.List;
import java.util.UUID;

/**
 * D'où viennent les écarts fournisseurs à extraire.
 *
 * <p>Déclaré ici, par celui qui s'en sert, et réalisé dans
 * {@code infrastructure} : c'est l'inversion des dépendances (§18.3 #3). Le
 * service d'extraction se vérifie ainsi sans base.
 */
public interface SupplierNcExportRowsPort {

    /**
     * Les écarts du client, filtrés, au plus {@code limite} lignes.
     *
     * <p>La limite est reçue et non décidée ici : c'est le service qui demande
     * une ligne de plus que la borne, pour distinguer « exactement la borne »
     * de « il y en a plus ».
     */
    List<SupplierNcExportRow> rows(UUID tenantId, SupplierNcExportFilter filter, int limite);
}
