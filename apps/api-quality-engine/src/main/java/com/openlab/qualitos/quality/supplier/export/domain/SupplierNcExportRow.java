package com.openlab.qualitos.quality.supplier.export.domain;

import java.time.LocalDate;
import java.time.Instant;

/**
 * UN ÉCART FOURNISSEUR, réduit à ce qui s'écrit dans un classeur.
 *
 * <p>Java pur : ni entité de persistance, ni DTO web. C'est ce qui permet de
 * vérifier chaque colonne sans base et sans contexte de sécurité.
 *
 * <p>Les codes arrivent BRUTS — un statut, une gravité —, parce que les mots
 * viennent du demandeur : lui seul sait dans quelle langue il lit. Les
 * booléens aussi : ils sortent en {@code YES} / {@code NO}, que le demandeur
 * traduit comme le reste.
 */
public record SupplierNcExportRow(
        String reference,
        String supplierCode,
        String supplierName,
        String lotReference,
        String partNumber,
        Integer partQuantity,
        String description,
        /** Code brut : MINOR, MAJOR, CRITICAL. */
        String severity,
        /** Code brut : OPEN, IN_REVIEW, RESOLVED, REJECTED. */
        String status,
        LocalDate detectedOn,
        LocalDate resolvedOn,
        String resolution,
        /** Le 8D a-t-il été demandé au fournisseur ? */
        boolean eightDRequested,
        /** L'a-t-il rendu ? C'est l'écart entre les deux qui se relance. */
        boolean eightDReceived,
        long documentCount,
        Instant createdAt) {
}
