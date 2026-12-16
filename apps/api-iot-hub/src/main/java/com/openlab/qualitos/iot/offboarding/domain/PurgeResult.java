package com.openlab.qualitos.iot.offboarding.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Ce que l'effacement d'un client a retiré du hub IoT.
 *
 * @param deletedRows        lignes effacées par table, dans l'ordre d'effacement
 * @param aggregateRefreshed vrai si l'agrégat horaire TimescaleDB existe et a été
 *                           recalculé après l'effacement — sans ce recalcul, ses
 *                           lignes matérialisées du client survivraient à la
 *                           suppression des mesures
 */
public record PurgeResult(Map<String, Long> deletedRows, boolean aggregateRefreshed) {

    public PurgeResult {
        Objects.requireNonNull(deletedRows, "deletedRows");
        deletedRows.forEach((table, count) -> {
            if (table == null || table.isBlank() || count == null || count < 0) {
                throw new IllegalArgumentException("compte d'effacement invalide : " + table + "=" + count);
            }
        });
        deletedRows = Collections.unmodifiableMap(new LinkedHashMap<>(deletedRows));
    }

    /** Le nombre total de lignes effacées. */
    public long total() {
        return deletedRows.values().stream().mapToLong(Long::longValue).sum();
    }
}
