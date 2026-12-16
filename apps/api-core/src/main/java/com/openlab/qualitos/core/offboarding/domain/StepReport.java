package com.openlab.qualitos.core.offboarding.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Ce qu'une étape de l'effacement a effacé.
 *
 * @param counts   le détail compté (lignes par table, comptes, fichiers…), dans l'ordre où il a été produit
 * @param note     ce qui ne se compte pas (nom de la collection supprimée…), ou {@code null}
 */
public record StepReport(Map<String, Long> counts, String note, Instant completedAt) {
    public StepReport {
        counts = Collections.unmodifiableMap(new LinkedHashMap<>(Objects.requireNonNull(counts, "counts")));
        Objects.requireNonNull(completedAt, "completedAt");
    }

    public long total() {
        return counts.values().stream().mapToLong(Long::longValue).sum();
    }
}
