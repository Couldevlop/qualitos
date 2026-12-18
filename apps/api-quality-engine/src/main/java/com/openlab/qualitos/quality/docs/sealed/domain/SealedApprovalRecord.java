package com.openlab.qualitos.quality.docs.sealed.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * La preuve conservée par la GED sur une version acceptée sous sceau : l'approbation
 * telle que vérifiée, la version qui l'a reçue, qui l'a versée et quand.
 */
public record SealedApprovalRecord(UUID id, UUID tenantId, UUID documentId, UUID versionId, int versionNumber,
                                   SealedApproval approval, UUID acceptedBy, Instant acceptedAt) {
}
