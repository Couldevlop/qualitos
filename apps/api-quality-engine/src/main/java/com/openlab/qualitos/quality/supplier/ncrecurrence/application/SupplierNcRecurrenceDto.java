package com.openlab.qualitos.quality.supplier.ncrecurrence.application;

import java.time.LocalDate;
import java.util.UUID;

/** Ce que l'application rend : ses propres types, jamais ceux du cadre (§18.3 #4). */
public final class SupplierNcRecurrenceDto {

    private SupplierNcRecurrenceDto() {}

    /** Une ligne à cocher : la référence, et le descriptif qui la fait reconnaître. */
    public record SimilarRow(UUID id, String reference, String description,
                             String severity, String status, LocalDate detectedOn) {}
}
