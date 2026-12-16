package com.openlab.qualitos.iot.offboarding.web;

import com.openlab.qualitos.iot.offboarding.domain.PurgeResult;

import java.util.Map;

/** Réponse de la purge : les comptes par table, et le recalcul de l'agrégat. */
public record PurgeResponse(Map<String, Long> deletedRows, boolean aggregateRefreshed) {

    static PurgeResponse of(PurgeResult result) {
        return new PurgeResponse(result.deletedRows(), result.aggregateRefreshed());
    }
}
