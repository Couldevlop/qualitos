package com.openlab.qualitos.quality.docs.sealed.infrastructure;

import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.docs.DocumentBlob;
import com.openlab.qualitos.quality.docs.DocumentBlobRepository;
import com.openlab.qualitos.quality.docs.DocumentDto;
import com.openlab.qualitos.quality.docs.DocumentLifecycle;
import com.openlab.qualitos.quality.docs.DocumentService;
import com.openlab.qualitos.quality.docs.DocumentType;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.docs.DocumentVersionRepository;
import com.openlab.qualitos.quality.docs.VersionStatus;
import com.openlab.qualitos.quality.docs.sealed.application.SealedApprovalService;
import com.openlab.qualitos.quality.docs.sealed.application.SealedApprovalView;
import com.openlab.qualitos.quality.docs.sealed.application.SealedDocumentNotFoundException;
import com.openlab.qualitos.quality.docs.sealed.domain.SealSource;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApproval;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRefusedException;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedSignatory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * L'approbation scellée sur un VRAI PostgreSQL et avec la VRAIE signature hybride :
 * une procédure en brouillon, fichier joint, reçoit le sceau, passe approuvée puis
 * publiée par la publication ordinaire de la GED, la preuve est conservée (V196) et
 * l'acceptation journalisée ; un sceau invérifiable ne laisse aucune trace.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class SealedApprovalOnPostgresTest {

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void surLeVraiServeur(DynamicPropertyRegistry registre) {
        registre.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registre.add("spring.datasource.username", POSTGRES::getUsername);
        registre.add("spring.datasource.password", POSTGRES::getPassword);
        registre.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registre.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registre.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registre.add("spring.flyway.enabled", () -> "true");
        registre.add("spring.flyway.locations", () -> "classpath:db/migration");
        registre.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registre.add("spring.flyway.user", POSTGRES::getUsername);
        registre.add("spring.flyway.password", POSTGRES::getPassword);
        registre.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
                () -> "http://localhost:9999/realms/test");
    }

    @Autowired
    private SealedApprovalService sealed;
    @Autowired
    private DocumentService documents;
    @Autowired
    private DocumentVersionRepository versions;
    @Autowired
    private DocumentBlobRepository blobs;
    @Autowired
    private HybridSignatureService signer;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TransactionTemplate tx;

    private final UUID tenant = UUID.randomUUID();
    private final UUID author = UUID.randomUUID();
    private static final String CONTENT = "{\"t\":\"Maîtrise des non-conformités\",\"s\":[]}";

    @BeforeEach
    void asTheAuthor() {
        TenantContext.setTenantId(tenant.toString());
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                Jwt.withTokenValue("t").header("alg", "RS256").subject(author.toString()).build(), List.of()));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void a_sealed_approval_publishes_the_version_keeps_the_proof_and_is_audited() {
        UUID[] ids = procedureDraftWithFile("PR-QUA-001", DocumentType.PROCEDURE);
        SealedApproval approval = sealedBy(tenant, CONTENT, "tx-anchored-1");

        SealedApprovalView view = tx.execute(s -> sealed.accept(ids[0], ids[1], approval));

        DocumentDto.DocumentResponse doc = documents.findById(ids[0]);
        assertThat(doc.currentVersionId()).isEqualTo(ids[1]);
        assertThat(doc.lifecycle()).isEqualTo(DocumentLifecycle.IN_FORCE);
        assertThat(doc.versions()).singleElement().satisfies(v -> {
            assertThat(v.status()).isEqualTo(VersionStatus.PUBLISHED);
            // L'auteur a signé seul : la règle « l'auteur ne signe pas » ne s'applique pas ici.
            assertThat(v.approvedBy()).isEqualTo(author).isEqualTo(v.authorId());
            assertThat(v.publishedAt()).isNotNull();
        });
        assertThat(view.sealedHash()).isEqualTo(sha256(CONTENT));
        assertThat(sealed.list(ids[0])).singleElement().satisfies(p -> {
            assertThat(p.versionId()).isEqualTo(ids[1]);
            assertThat(p.anchorTxRef()).isEqualTo("tx-anchored-1");
            assertThat(p.signatories()).extracting(SealedApprovalView.Signatory::displayName)
                    .containsExactly("Claire Martin");
        });
        assertThat(jdbc.queryForObject("SELECT sealed_content FROM document_version_seals WHERE "
                + "document_version_id = ?", String.class, ids[1])).isEqualTo(CONTENT);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_events WHERE tenant_id = ? AND action = ? "
                + "AND resource_id = ?", Long.class, tenant, "document.version.sealed_approval.accepted", ids[0]))
                .isEqualTo(1L);
        // Une version ne reçoit le sceau qu'une fois, ce que la table garantit aussi.
        assertThatThrownBy(() -> tx.execute(s -> sealed.accept(ids[0], ids[1], approval)))
                .isInstanceOf(SealedApprovalRefusedException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO document_version_seals (id, tenant_id, document_id, "
                + "document_version_id, version_number, source, source_id, source_version, sealed_hash, "
                + "sealed_content, seal_signature, anchor_tx_ref, signatories_json, accepted_by, accepted_at) "
                + "SELECT gen_random_uuid(), tenant_id, document_id, document_version_id, version_number, source, "
                + "source_id, source_version, sealed_hash, sealed_content, seal_signature, anchor_tx_ref, "
                + "signatories_json, accepted_by, accepted_at FROM document_version_seals WHERE "
                + "document_version_id = ?", ids[1])).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void an_unverifiable_seal_publishes_nothing_and_keeps_nothing() {
        UUID[] ids = procedureDraftWithFile("PR-QUA-002", DocumentType.PROCEDURE);
        SealedApproval good = sealedBy(tenant, CONTENT, "tx-1");
        SealedApproval tampered = new SealedApproval(SealSource.PROCEDURE, good.sourceId(), good.sourceVersion(),
                good.sealedHash(), CONTENT + " ", good.sealSignature(), "tx-1", good.signatories());
        SealedApproval otherTenant = sealedBy(UUID.randomUUID(), CONTENT, "tx-1");
        SealedApproval unanchored = new SealedApproval(SealSource.PROCEDURE, good.sourceId(), good.sourceVersion(),
                good.sealedHash(), CONTENT, good.sealSignature(), " ", good.signatories());

        for (SealedApproval bad : List.of(tampered, otherTenant, unanchored)) {
            assertThatThrownBy(() -> tx.execute(s -> sealed.accept(ids[0], ids[1], bad)))
                    .isInstanceOf(SealedApprovalRefusedException.class);
        }
        assertThat(documents.findById(ids[0]).versions()).singleElement()
                .satisfies(v -> assertThat(v.status()).isEqualTo(VersionStatus.DRAFT));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM document_version_seals WHERE document_id = ?",
                Long.class, ids[0])).isZero();
    }

    @Test
    void only_a_procedure_document_takes_a_seal_and_another_tenant_sees_nothing() {
        UUID[] form = procedureDraftWithFile("FO-001", DocumentType.FORM);
        assertThatThrownBy(() -> tx.execute(s -> sealed.accept(form[0], form[1], sealedBy(tenant, CONTENT, "t"))))
                .hasMessage("Seul un document de type procédure reçoit une approbation scellée.");

        UUID[] ids = procedureDraftWithFile("PR-QUA-003", DocumentType.PROCEDURE);
        tx.execute(s -> sealed.accept(ids[0], ids[1], sealedBy(tenant, CONTENT, "tx-3")));

        TenantContext.setTenantId(UUID.randomUUID().toString());
        assertThatThrownBy(() -> sealed.list(ids[0])).isInstanceOf(SealedDocumentNotFoundException.class);
        assertThatThrownBy(() -> tx.execute(s -> sealed.accept(ids[0], ids[1], sealedBy(tenant, CONTENT, "t"))))
                .isInstanceOf(SealedDocumentNotFoundException.class);
    }

    @Test
    void the_real_verifier_refuses_an_unreadable_envelope() {
        HybridSealVerifier verifier = new HybridSealVerifier(signer);
        byte[] msg = "procedure:x".getBytes(StandardCharsets.UTF_8);
        assertThat(verifier.verifies(msg, "pas-une-enveloppe")).isFalse();
        assertThat(verifier.verifies(msg, signer.sign("procedure", msg).encode())).isTrue();
        assertThat(verifier.verifies("autre".getBytes(StandardCharsets.UTF_8),
                signer.sign("procedure", msg).encode())).isFalse();
    }

    /** Un document du type donné, sa première version en brouillon avec un fichier joint. */
    private UUID[] procedureDraftWithFile(String code, DocumentType type) {
        return tx.execute(s -> {
            DocumentDto.DocumentResponse d = documents.createDocument(new DocumentDto.CreateDocumentRequest(code,
                    "Maîtrise", null, type, author, false, "Texte du document", null, "v1", null, null));
            UUID versionId = d.versions().get(0).id();
            DocumentBlob blob = new DocumentBlob();
            blob.setTenantId(tenant);
            blob.setSha256(sha256(code + tenant));
            blob.setObjectKey("test/" + UUID.randomUUID());
            blob.setContentType("application/pdf");
            blob.setOriginalSize(4);
            blob.setStoredSize(4);
            DocumentBlob saved = blobs.save(blob);
            DocumentVersion v = versions.findById(versionId).orElseThrow();
            v.setBlob(saved);
            v.setFileName(code + ".pdf");
            versions.save(v);
            return new UUID[]{d.id(), versionId};
        });
    }

    /** Ce que « Nouveau processus » scelle : l'empreinte du contenu, signée pour le client, ancrée. */
    private SealedApproval sealedBy(UUID signedForTenant, String content, String anchor) {
        UUID procedureId = UUID.randomUUID();
        String hash = sha256(content);
        String message = "procedure:" + signedForTenant + ":" + procedureId + ":1.0:" + hash;
        String envelope = signer.sign("procedure", message.getBytes(StandardCharsets.UTF_8)).encode();
        return new SealedApproval(SealSource.PROCEDURE, procedureId, "1.0", hash, content, envelope, anchor,
                List.of(new SealedSignatory(author, "Claire Martin", "Responsable qualité",
                        Instant.parse("2026-12-10T09:00:00Z"), hash)));
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
