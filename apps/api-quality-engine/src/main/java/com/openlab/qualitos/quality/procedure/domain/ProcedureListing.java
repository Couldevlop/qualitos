package com.openlab.qualitos.quality.procedure.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Une ligne de la liste des procédures : les seules colonnes de résumé, sans le
 * contenu ni le journal, qu'on ne relit pas pour afficher une liste.
 */
public record ProcedureListing(UUID id, String code, String titre, String version, ProcedureStatus status,
                               Instant updatedAt) {
}
