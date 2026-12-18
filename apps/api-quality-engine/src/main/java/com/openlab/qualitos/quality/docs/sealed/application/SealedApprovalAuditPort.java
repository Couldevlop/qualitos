package com.openlab.qualitos.quality.docs.sealed.application;

import java.util.UUID;

/** Le journal d'audit chaîné du client. */
public interface SealedApprovalAuditPort {

    void record(UUID tenantId, UUID actorId, String action, UUID documentId, String summary, String payloadJson);
}
