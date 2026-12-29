package com.openlab.qualitos.quality.standards.normimport.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.auditlog.ActorType;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts;
import com.openlab.qualitos.quality.standards.normimport.domain.ImportedNorm;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** L'import dans le journal d'audit chaîné : l'attestation s'y lit, le texte de la norme n'y entre pas. */
@Component
public class AuditLogImportTrail implements NormImportPorts.ImportTrail {

    static final String ACTION = "standards.norm.imported";
    static final String RESOURCE_TYPE = "standard";

    private final AuditEventService events;
    private final ObjectMapper json;

    public AuditLogImportTrail(AuditEventService events, ObjectMapper json) {
        this.events = events;
        this.json = json;
    }

    @Override
    public void recordImport(ImportedNorm norm, NormImportPorts.Attestation attestation,
                             NormImportPorts.Registered registered) {
        String payload = json.createObjectNode()
                .put("standardCode", norm.code())
                .put("adoptionId", registered.adoptionId().toString())
                .put("requirements", norm.requirements().count())
                .put("rightsConfirmed", true)
                .put("aiTextAllowed", attestation.aiTextAllowed())
                .toString();
        events.recordForTenant(UUID.fromString(TenantContext.getTenantId()),
                new AuditEventDto.RecordEventRequest(null, ActorType.USER, attestation.actorId(), ACTION,
                        RESOURCE_TYPE, registered.standardId(), "Norme importée : " + norm.code(), payload,
                        null, null));
    }
}
