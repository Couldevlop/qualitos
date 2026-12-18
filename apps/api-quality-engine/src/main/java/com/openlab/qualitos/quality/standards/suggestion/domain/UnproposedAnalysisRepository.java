package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Port de persistance des analyses restées sans proposition : l'IA a lu cette
 * version du document pour cette clause visée, et rien n'en est sorti (« ne
 * convient pas », réponse écartée, passage introuvable, candidat sans réponse).
 *
 * <p>Ce registre ne sert qu'à ne pas solliciter l'IA une seconde fois sur la même
 * version : il ne porte ni verdict ni justification, ne s'affiche nulle part et
 * n'entre dans aucun compte. Une nouvelle version du document se réanalyse.
 */
public interface UnproposedAnalysisRepository {

    /** Cette version du document a-t-elle déjà été soumise à l'IA pour cette clause, sans proposition ? */
    boolean exists(UUID tenantId, UUID sourceEvidenceId, ClauseKey target, UUID documentVersionId);

    /** Consigne l'analyse ; sans effet si elle l'est déjà (deux analyses simultanées). */
    void record(UUID tenantId, UUID sourceEvidenceId, ClauseKey target, UUID documentVersionId, Instant at);
}
