package com.openlab.qualitos.quality.standards.normimport.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.standards.ObligationLevel;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportPorts;
import com.openlab.qualitos.quality.standards.normimport.domain.ImportedNorm;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AuditLogImportTrailTest {

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void le_journal_dit_qui_a_atteste_quoi_sans_le_texte_de_la_norme() throws Exception {
        UUID tenant = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        TenantContext.setTenantId(tenant.toString());
        AuditEventService events = mock(AuditEventService.class);
        ImportedNorm norm = new ImportedNorm("A\"1", "Nom", "1", "", List.of(new ImportedNorm.Section("4", "S",
                List.of(new ImportedNorm.Clause("4.1", "C", List.of(new ImportedNorm.Requirement("4.1.1",
                        "TEXTE PROTÉGÉ", ObligationLevel.MUST, "", null)))))));
        NormImportPorts.Registered registered = new NormImportPorts.Registered(UUID.randomUUID(), UUID.randomUUID());

        new AuditLogImportTrail(events, new ObjectMapper()).recordImport(norm,
                new NormImportPorts.Attestation(actor, Instant.now(), false), registered);

        ArgumentCaptor<AuditEventDto.RecordEventRequest> event =
                ArgumentCaptor.forClass(AuditEventDto.RecordEventRequest.class);
        verify(events).recordForTenant(eq(tenant), event.capture());
        assertThat(event.getValue().actorUserId()).isEqualTo(actor);
        assertThat(event.getValue().resourceId()).isEqualTo(registered.standardId());
        JsonNode payload = new ObjectMapper().readTree(event.getValue().payloadJson());
        assertThat(payload.get("standardCode").asText()).isEqualTo("A\"1");
        assertThat(payload.get("requirements").asInt()).isEqualTo(1);
        assertThat(payload.get("aiTextAllowed").asBoolean()).isFalse();
        assertThat(event.getValue().toString()).doesNotContain("PROTÉGÉ");
    }
}
