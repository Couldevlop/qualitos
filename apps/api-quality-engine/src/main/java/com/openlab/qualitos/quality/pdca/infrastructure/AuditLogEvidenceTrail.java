package com.openlab.qualitos.quality.pdca.infrastructure;

import com.openlab.qualitos.quality.auditlog.ActorType;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.pdca.application.EvidenceAuditPort;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidence;

import java.util.UUID;

/**
 * Inscrit les preuves au journal chaîné du client. Le nom d'origine y figure —
 * il dit QUELLE pièce — mais jamais la clé d'objet : elle donnerait un chemin de
 * stockage dans un journal qui se relit et s'exporte.
 */
class AuditLogEvidenceTrail implements EvidenceAuditPort {

    private final AuditEventService auditEvents;

    AuditLogEvidenceTrail(AuditEventService auditEvents) {
        this.auditEvents = auditEvents;
    }

    @Override
    public void record(UUID actor, String action, PdcaStepEvidence evidence, String summary) {
        auditEvents.recordForTenant(evidence.tenantId(), new AuditEventDto.RecordEventRequest(
                null,
                actor == null ? ActorType.SYSTEM : ActorType.USER,
                actor,
                action,
                "pdca_step_evidence",
                evidence.id(),
                summary,
                payload(evidence),
                null,
                null));
    }

    private static String payload(PdcaStepEvidence e) {
        return "{\"cycleId\":\"" + e.cycleId()
                + "\",\"stepId\":\"" + e.stepId()
                + "\",\"contentType\":\"" + e.contentType()
                + "\",\"sizeBytes\":" + e.sizeBytes()
                + ",\"originalFilename\":" + jsonString(e.originalFilename()) + "}";
    }

    /** Le nom est déjà assaini à l'entrée, mais le journal ne dépend pas d'une hypothèse tenue ailleurs. */
    private static String jsonString(String value) {
        if (value == null) {
            return "null";
        }
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
