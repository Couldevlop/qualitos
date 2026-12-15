package com.openlab.qualitos.quality.offboarding.domain;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ce que l'effacement d'un client a effacé, étape par étape. Une étape non
 * faite vaut {@code null} : c'est ce qui permet à un effacement relancé de
 * reprendre là où le précédent s'est arrêté.
 *
 * @param deletedRows        lignes effacées par table, dans l'ordre d'effacement
 * @param auditTrail         la piste d'audit du client effacée par le mécanisme dédié
 * @param filesDeleted       objets effacés sous {@code tenants/{id}/}
 * @param archivesDeleted    archives d'export effacées sous {@code offboarding/{id}/}
 * @param ragCollection      la collection vectorielle supprimée par ai-service
 */
public record PurgeReport(Map<String, Long> deletedRows, AuditTrailErasure auditTrail, Long filesDeleted,
                          Long archivesDeleted, String ragCollection) {

    public PurgeReport {
        deletedRows = deletedRows == null ? null
                : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(deletedRows));
    }

    /** La piste d'audit effacée : événements, compteur, reçus d'ancrage. */
    public record AuditTrailErasure(long events, long counters, long anchorReceipts) {
    }

    public static PurgeReport empty() {
        return new PurgeReport(null, null, null, null, null);
    }

    public boolean databaseDone() {
        return deletedRows != null && auditTrail != null;
    }

    public boolean filesDone() {
        return filesDeleted != null && archivesDeleted != null;
    }

    public boolean ragDone() {
        return ragCollection != null;
    }

    public boolean complete() {
        return databaseDone() && filesDone() && ragDone();
    }

    public PurgeReport withDatabase(Map<String, Long> rows, AuditTrailErasure trail) {
        return new PurgeReport(rows, trail, filesDeleted, archivesDeleted, ragCollection);
    }

    public PurgeReport withFiles(long files, long archives) {
        return new PurgeReport(deletedRows, auditTrail, files, archives, ragCollection);
    }

    public PurgeReport withRag(String collection) {
        return new PurgeReport(deletedRows, auditTrail, filesDeleted, archivesDeleted, collection);
    }
}
