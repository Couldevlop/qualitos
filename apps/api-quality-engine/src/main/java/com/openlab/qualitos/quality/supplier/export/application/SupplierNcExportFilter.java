package com.openlab.qualitos.quality.supplier.export.application;

import com.openlab.qualitos.quality.supplier.NonConformitySeverity;
import com.openlab.qualitos.quality.supplier.NonConformityStatus;

import java.util.UUID;

/**
 * CE QUE L'ÉCRAN MONTRE, et donc ce que le classeur porte.
 *
 * <p>Exactement les trois filtres de la liste — fournisseur, statut, gravité —,
 * ni plus ni moins : un filtre de plus ici serait sans effet à l'écran, un de
 * moins ferait sortir des écarts que l'écran cachait. Le bouton est posé
 * au-dessus d'une liste filtrée ; il doit extraire celle-là.
 *
 * <p>Le client n'y figure PAS : il vient du jeton, jamais du corps d'une
 * requête (§18.2 #2).
 */
public record SupplierNcExportFilter(
        /** Renseigné sur la fiche d'un fournisseur, nul sur la vue transverse. */
        UUID supplierId,
        NonConformityStatus status,
        NonConformitySeverity severity) {
}
