package com.openlab.qualitos.quality.docs.sealed.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.openlab.qualitos.quality.auditlog.ActorType;
import com.openlab.qualitos.quality.auditlog.AuditEventDto;
import com.openlab.qualitos.quality.auditlog.AuditEventService;
import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.docs.Document;
import com.openlab.qualitos.quality.docs.DocumentBlob;
import com.openlab.qualitos.quality.docs.DocumentRepository;
import com.openlab.qualitos.quality.docs.DocumentService;
import com.openlab.qualitos.quality.docs.DocumentStatus;
import com.openlab.qualitos.quality.docs.DocumentType;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.docs.DocumentVersionNotFoundException;
import com.openlab.qualitos.quality.docs.DocumentVersionRepository;
import com.openlab.qualitos.quality.docs.VersionStatus;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRecord;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedGedVersion;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedSamples;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Les adaptateurs, sans base : correspondance des états, refus et journal. */
class SealedApprovalAdaptersTest {

    private final DocumentRepository documents = mock(DocumentRepository.class);
    private final DocumentVersionRepository versions = mock(DocumentVersionRepository.class);
    private final SealedApprovalJpaRepository seals = mock(SealedApprovalJpaRepository.class);
    private final ObjectMapper json = JsonMapper.builder().findAndAddModules().build();
    private final SealedApprovalRepositoryAdapter repository =
            new SealedApprovalRepositoryAdapter(documents, versions, seals, json);

    @AfterEach
    void clear() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void a_version_of_another_tenant_is_never_found() {
        UUID doc = UUID.randomUUID();
        when(documents.findByIdAndTenantId(doc, SealedSamples.TENANT)).thenReturn(Optional.empty());

        assertThat(repository.findVersion(SealedSamples.TENANT, doc, UUID.randomUUID())).isEmpty();
        assertThat(repository.documentExists(SealedSamples.TENANT, doc)).isFalse();
        verifyNoInteractions(versions);
    }

    @Test
    void the_ged_state_is_mapped_onto_the_domain_view() {
        UUID doc = UUID.randomUUID();
        UUID ver = UUID.randomUUID();
        Document d = new Document();
        d.setType(DocumentType.PROCEDURE);
        d.setStatus(DocumentStatus.ACTIVE);
        DocumentVersion v = new DocumentVersion();
        v.setVersionNumber(3);
        v.setStatus(VersionStatus.DRAFT);
        v.setBlob(new DocumentBlob());
        when(documents.findByIdAndTenantId(doc, SealedSamples.TENANT)).thenReturn(Optional.of(d));
        when(versions.findByIdAndDocumentId(ver, doc)).thenReturn(Optional.of(v));
        when(seals.existsByTenantIdAndDocumentVersionId(SealedSamples.TENANT, ver)).thenReturn(false);

        SealedGedVersion view = repository.findVersion(SealedSamples.TENANT, doc, ver).orElseThrow();
        assertThat(view.versionNumber()).isEqualTo(3);
        assertThat(view.documentId()).isEqualTo(doc);
        // Accepté : c'est bien une procédure, en brouillon, avec son fichier, jamais scellée.
        assertThat(view.acceptSealedApproval(SealedSamples.approval(), SealedSamples.verifier(),
                SealedSamples.AUTHOR, Instant.EPOCH)).isNotNull();
        assertThat(repository.documentExists(SealedSamples.TENANT, doc)).isTrue();
    }

    @Test
    void a_proof_goes_to_the_table_and_comes_back_identical() {
        SealedGedVersion v = SealedSamples.acceptable();
        SealedApprovalRecord record = v.acceptSealedApproval(SealedSamples.approval(), SealedSamples.verifier(),
                SealedSamples.AUTHOR, Instant.parse("2026-12-18T12:00:00Z"));

        repository.save(record);

        ArgumentCaptor<SealedApprovalJpaEntity> row = ArgumentCaptor.forClass(SealedApprovalJpaEntity.class);
        verify(seals).saveAndFlush(row.capture());
        assertThat(row.getValue().getSource()).isEqualTo("PROCEDURE");
        assertThat(row.getValue().getSealedContent()).isEqualTo(SealedSamples.CONTENT);
        assertThat(row.getValue().getSignatoriesJson()).contains("Claire Martin", "Paul Pilote");
        when(seals.findByTenantIdAndDocumentIdOrderByVersionNumberDesc(SealedSamples.TENANT, v.documentId()))
                .thenReturn(List.of(row.getValue()));

        SealedApprovalRecord back = repository.findByDocument(SealedSamples.TENANT, v.documentId()).get(0);
        assertThat(back.id()).isEqualTo(record.id());
        assertThat(back.versionId()).isEqualTo(record.versionId());
        assertThat(back.versionNumber()).isEqualTo(2);
        assertThat(back.acceptedBy()).isEqualTo(SealedSamples.AUTHOR);
        assertThat(back.approval().sealedHash()).isEqualTo(SealedSamples.HASH);
        assertThat(back.approval().signatories()).isEqualTo(record.approval().signatories());
        // Relue, la preuve se revérifie entièrement.
        back.approval().verify(SealedSamples.TENANT, SealedSamples.verifier());
    }

    @Test
    void an_unreadable_signatory_column_is_an_error_not_an_empty_list() {
        SealedApprovalJpaEntity e = new SealedApprovalJpaEntity();
        e.setSignatoriesJson("{pas du json");
        when(seals.findByTenantIdAndDocumentIdOrderByVersionNumberDesc(any(), any())).thenReturn(List.of(e));
        assertThatThrownBy(() -> repository.findByDocument(SealedSamples.TENANT, UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class);

        ObjectMapper broken = mock(ObjectMapper.class);
        try {
            when(broken.writeValueAsString(any())).thenThrow(new com.fasterxml.jackson.core.JsonProcessingException("x") {
            });
        } catch (com.fasterxml.jackson.core.JsonProcessingException impossible) {
            throw new AssertionError(impossible);
        }
        SealedApprovalRecord record = SealedSamples.acceptable().acceptSealedApproval(SealedSamples.approval(),
                SealedSamples.verifier(), SealedSamples.AUTHOR, Instant.EPOCH);
        assertThatThrownBy(() -> new SealedApprovalRepositoryAdapter(documents, versions, seals, broken).save(record))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void the_lifecycle_approves_then_uses_the_ordinary_publication() {
        DocumentService service = mock(DocumentService.class);
        UUID doc = UUID.randomUUID();
        UUID ver = UUID.randomUUID();
        DocumentVersion v = new DocumentVersion();
        v.setStatus(VersionStatus.DRAFT);
        when(versions.findByIdAndDocumentId(ver, doc)).thenReturn(Optional.of(v));
        Instant at = Instant.parse("2026-12-11T10:00:00Z");

        new GedLifecycleAdapter(versions, service).approveAndPublish(doc, ver, SealedSamples.OTHER, at);

        assertThat(v.getStatus()).isEqualTo(VersionStatus.APPROVED);
        assertThat(v.getApprovedBy()).isEqualTo(SealedSamples.OTHER);
        assertThat(v.getApprovedAt()).isEqualTo(at);
        var order = inOrder(versions, service);
        order.verify(versions).save(v);
        order.verify(service).publishVersion(doc, ver);

        assertThatThrownBy(() -> new GedLifecycleAdapter(versions, service)
                .approveAndPublish(doc, UUID.randomUUID(), null, at))
                .isInstanceOf(DocumentVersionNotFoundException.class);
    }

    @Test
    void the_verifier_delegates_to_the_common_signature_and_refuses_an_unreadable_envelope() {
        com.openlab.qualitos.crypto.application.HybridSignatureService signer =
                mock(com.openlab.qualitos.crypto.application.HybridSignatureService.class);
        com.openlab.qualitos.crypto.domain.model.SignatureEnvelope envelope =
                new com.openlab.qualitos.crypto.domain.model.SignatureEnvelope(
                        com.openlab.qualitos.crypto.domain.model.SignatureEnvelope.CURRENT_VERSION, "audit-report",
                        "k1", Instant.EPOCH, List.of(new com.openlab.qualitos.crypto.domain.model.SignatureEnvelope.Part(
                        com.openlab.qualitos.crypto.domain.model.SignatureAlgorithm.ED25519, new byte[]{1},
                        new byte[]{2})));
        byte[] message = {9};
        HybridSealVerifier verifier = new HybridSealVerifier(signer);

        when(signer.verify(eq(message), any())).thenReturn(true);
        assertThat(verifier.verifies(message, envelope.encode())).isTrue();
        when(signer.verify(eq(message), any())).thenReturn(false);
        assertThat(verifier.verifies(message, envelope.encode())).isFalse();
        assertThat(verifier.verifies(message, "pas-une-enveloppe")).isFalse();
    }

    @Test
    void tenant_and_actor_come_from_the_token() {
        assertThatThrownBy(() -> new SealedApprovalContextAdapters.Tenant().requireTenantId())
                .isInstanceOf(MissingTenantContextException.class);
        TenantContext.setTenantId(SealedSamples.TENANT.toString());
        assertThat(new SealedApprovalContextAdapters.Tenant().requireTenantId()).isEqualTo(SealedSamples.TENANT);
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("t")
                .header("alg", "RS256").subject(SealedSamples.AUTHOR.toString()).build(), List.of()));
        assertThat(new SealedApprovalContextAdapters.Actor().currentUserId()).isEqualTo(SealedSamples.AUTHOR);
    }

    @Test
    void the_audit_goes_to_the_tenant_chained_journal() {
        AuditEventService events = mock(AuditEventService.class);
        SealedApprovalContextAdapters.Audit audit = new SealedApprovalContextAdapters.Audit(events);
        UUID doc = UUID.randomUUID();

        audit.record(SealedSamples.TENANT, SealedSamples.AUTHOR, "a", doc, "s", "{}");
        audit.record(SealedSamples.TENANT, null, "b", doc, "s", null);

        ArgumentCaptor<AuditEventDto.RecordEventRequest> req =
                ArgumentCaptor.forClass(AuditEventDto.RecordEventRequest.class);
        verify(events, org.mockito.Mockito.times(2)).recordForTenant(eq(SealedSamples.TENANT), req.capture());
        assertThat(req.getAllValues().get(0).actorType()).isEqualTo(ActorType.USER);
        assertThat(req.getAllValues().get(0).resourceType()).isEqualTo("document");
        assertThat(req.getAllValues().get(0).resourceId()).isEqualTo(doc);
        assertThat(req.getAllValues().get(1).actorType()).isEqualTo(ActorType.SYSTEM);
    }
}
