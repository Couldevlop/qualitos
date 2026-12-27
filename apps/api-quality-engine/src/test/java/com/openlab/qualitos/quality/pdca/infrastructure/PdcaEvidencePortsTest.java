package com.openlab.qualitos.quality.pdca.infrastructure;

import com.openlab.qualitos.quality.auditlog.ActorType;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.nonconformity.storage.StorageDisabledException;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidence;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Les ports du module : client du jeton, stockage objet, journal d'audit. */
@ExtendWith(MockitoExtension.class)
class PdcaEvidencePortsTest {

    private static final Duration TTL = Duration.ofMinutes(15);
    private static final UUID TENANT = UUID.randomUUID();

    @Mock ObjectProvider<ObjectStorage> provider;
    @Mock ObjectStorage storage;
    @Mock AuditEventService auditEvents;

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void le_client_vient_du_contexte_et_son_absence_se_dit() {
        assertThatThrownBy(() -> new TenantContextProvider().requireTenantId())
                .isInstanceOf(MissingTenantContextException.class);
        TenantContext.setTenantId(TENANT.toString());
        assertThat(new TenantContextProvider().requireTenantId()).isEqualTo(TENANT);
    }

    @Test
    void un_stockage_coupe_s_annonce() {
        ObjectEvidenceStorage port = new ObjectEvidenceStorage(provider);

        assertThatThrownBy(port::requireAvailable).isInstanceOf(StorageDisabledException.class);
    }

    @Test
    void le_stockage_actif_recoit_ecrit_et_efface() throws Exception {
        when(provider.getIfAvailable()).thenReturn(storage);
        when(storage.presignGet("k", TTL)).thenReturn(URI.create("https://minio.local/a.pdf?sig=x").toURL());
        ObjectEvidenceStorage port = new ObjectEvidenceStorage(provider);
        byte[] content = {1, 2};

        assertThatCode(port::requireAvailable).doesNotThrowAnyException();
        port.put("k", "application/pdf", content);
        port.delete("k");

        verify(storage).put("k", "application/pdf", content);
        verify(storage).delete("k");
        assertThat(port.readUrl("k", TTL)).isEqualTo("https://minio.local/a.pdf?sig=x");
        assertThat(port.readUrl("autre", TTL)).isNull();
    }

    private AuditEventDto.RecordEventRequest traced(UUID actor, String filename) {
        PdcaStepEvidence e = new PdcaStepEvidence(UUID.randomUUID(), TENANT, UUID.randomUUID(), UUID.randomUUID(),
                "tenants/cle-secrete.pdf", "application/pdf", 42, filename, actor, Instant.EPOCH);
        new AuditLogEvidenceTrail(auditEvents).record(actor, "pdca.step-evidence.uploaded", e, "Résumé");
        ArgumentCaptor<AuditEventDto.RecordEventRequest> req =
                ArgumentCaptor.forClass(AuditEventDto.RecordEventRequest.class);
        verify(auditEvents).recordForTenant(eq(TENANT), req.capture());
        assertThat(req.getValue().resourceId()).isEqualTo(e.id());
        assertThat(req.getValue().payloadJson()).contains("\"stepId\":\"" + e.stepId() + "\"")
                .contains("\"cycleId\":\"" + e.cycleId() + "\"").doesNotContain("cle-secrete");
        return req.getValue();
    }

    @Test
    void le_journal_nomme_l_auteur_et_echappe_un_nom_hostile() {
        UUID actor = UUID.randomUUID();

        AuditEventDto.RecordEventRequest r = traced(actor, "a\"b\\c.pdf");

        assertThat(r.action()).isEqualTo("pdca.step-evidence.uploaded");
        assertThat(r.resourceType()).isEqualTo("pdca_step_evidence");
        assertThat(r.actorType()).isEqualTo(ActorType.USER);
        assertThat(r.actorUserId()).isEqualTo(actor);
        assertThat(r.summary()).isEqualTo("Résumé");
        assertThat(r.payloadJson()).contains("a\\\"b\\\\c.pdf");
    }

    @Test
    void un_auteur_absent_est_consigne_comme_systeme() {
        AuditEventDto.RecordEventRequest r = traced(null, null);

        assertThat(r.actorType()).isEqualTo(ActorType.SYSTEM);
        assertThat(r.actorUserId()).isNull();
        assertThat(r.payloadJson()).contains("\"originalFilename\":null");
    }
}
