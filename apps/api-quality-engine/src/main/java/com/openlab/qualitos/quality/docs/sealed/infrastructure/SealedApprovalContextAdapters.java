package com.openlab.qualitos.quality.docs.sealed.infrastructure;

import com.openlab.qualitos.quality.auditlog.ActorType;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.common.CurrentUser;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.docs.sealed.application.ActorProvider;
import com.openlab.qualitos.quality.docs.sealed.application.SealedApprovalAuditPort;
import com.openlab.qualitos.quality.docs.sealed.application.TenantProvider;

import java.util.UUID;

/** Client et acteur lus du jeton, journal chaîné du client : l'outillage commun. */
final class SealedApprovalContextAdapters {

    /** Le type de ressource des événements de la GED. */
    static final String RESOURCE_TYPE = "document";

    private SealedApprovalContextAdapters() {
    }

    static final class Tenant implements TenantProvider {
        @Override
        public UUID requireTenantId() {
            if (!TenantContext.hasTenant()) {
                throw new MissingTenantContextException();
            }
            return UUID.fromString(TenantContext.getTenantId());
        }
    }

    static final class Actor implements ActorProvider {
        @Override
        public UUID currentUserId() {
            return CurrentUser.requireUserId();
        }
    }

    static final class Audit implements SealedApprovalAuditPort {
        private final AuditEventService events;

        Audit(AuditEventService events) {
            this.events = events;
        }

        @Override
        public void record(UUID tenantId, UUID actorId, String action, UUID documentId, String summary,
                           String payloadJson) {
            events.recordForTenant(tenantId, new AuditEventDto.RecordEventRequest(null,
                    actorId == null ? ActorType.SYSTEM : ActorType.USER, actorId, action, RESOURCE_TYPE,
                    documentId, summary, payloadJson, null, null));
        }
    }
}
