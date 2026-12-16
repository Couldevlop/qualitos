package com.openlab.qualitos.core.offboarding.infrastructure;

import com.openlab.qualitos.core.platformaudit.PlatformAuditAction;
import com.openlab.qualitos.core.platformaudit.PlatformAuditService;
import com.openlab.qualitos.core.offboarding.application.OffboardingPorts;

import java.util.UUID;

/** Inscrit les actes de fin de contrat au journal de la plateforme (ADR 0109). */
public class PlatformJournalAdapter implements OffboardingPorts.PlatformJournal {

    static final String TARGET_TYPE = "TENANT";

    private final PlatformAuditService audit;

    public PlatformJournalAdapter(PlatformAuditService audit) {
        this.audit = audit;
    }

    @Override
    public void record(OffboardingPorts.OffboardingEvent event, UUID tenantId, String summary, String payloadJson) {
        PlatformAuditAction action = switch (event) {
            case EXPORT_REQUESTED -> PlatformAuditAction.TENANT_EXPORT_REQUESTED;
            case EXPORTED -> PlatformAuditAction.TENANT_EXPORTED;
            case PURGE_STARTED -> PlatformAuditAction.TENANT_PURGE_STARTED;
            case PURGED -> PlatformAuditAction.TENANT_PURGED;
        };
        audit.record(action, TARGET_TYPE, tenantId, tenantId, summary, payloadJson);
    }
}
