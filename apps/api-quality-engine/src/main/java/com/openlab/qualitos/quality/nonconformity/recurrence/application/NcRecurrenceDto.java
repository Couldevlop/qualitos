package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Les types rendus par l'application. Ils lui appartiennent : aucune entité JPA
 * ni type du cadre ne traverse (§18.3 #4).
 */
public final class NcRecurrenceDto {

    private NcRecurrenceDto() {
    }

    /** Un écart antérieur proposé au lecteur. */
    public record SimilarRow(UUID id, String reference, String title, String severity,
                             Instant detectedAt) {}

    /**
     * Ce que la fenêtre de relecture montre d'un écart : son titre, la cause
     * racine retenue, les actions ouvertes pour y répondre.
     *
     * @param rootCause  {@code null} tant que l'analyse n'a pas conclu — et le
     *                   dire est utile : un écart sans cause racine n'a pas
     *                   encore été compris, ce qui pèse dans la décision de le
     *                   rapprocher ou non.
     */
    public record Summary(UUID id, String reference, String title, String description,
                          String severity, String status, Instant detectedAt,
                          String rootCause, List<CapaLine> capas) {}

    /** Une action née de cet écart. */
    public record CapaLine(UUID id, String reference, String title, String status) {}
}
