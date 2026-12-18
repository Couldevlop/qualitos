package com.openlab.qualitos.quality.procedure.application;

import java.util.UUID;

/** Consigne au journal chaîné du client les actes qui engagent : génération, validation, signature, approbation, versement. */
public interface ProcedureAuditPort {
    void record(UUID tenantId, UUID actorId, String action, UUID procedureId, String summary);
}
