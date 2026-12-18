package com.openlab.qualitos.quality.procedure.infrastructure.grounding;

import com.openlab.qualitos.quality.docs.Document;
import com.openlab.qualitos.quality.docs.DocumentRepository;
import com.openlab.qualitos.quality.docs.DocumentStatus;
import com.openlab.qualitos.quality.docs.DocumentType;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.docs.VersionStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Les requêtes du corpus RAG sur un VRAI PostgreSQL, migrations Flyway jouées (V195
 * et V197 comprises) : seule la version publiée en vigueur d'un document actif du
 * client est à verser ; une fois versée elle ne l'est plus ; en échec, elle ne
 * revient qu'à son échéance et tant que ses tentatives ne sont pas épuisées.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class ProcedureRagIngestionOnPostgresTest {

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
    private DocumentRepository documents;
    @Autowired
    private PublishedGedVersionQuery query;
    @Autowired
    private ProcedureRagIngestionJpaRepository ingestions;

    private UUID document(UUID tenant, String code, VersionStatus status) {
        Document d = new Document();
        d.setTenantId(tenant);
        d.setCode(code);
        d.setTitle("Titre " + code);
        d.setType(DocumentType.PROCEDURE);
        d.setOwnerId(UUID.randomUUID());
        DocumentVersion v = new DocumentVersion();
        v.setDocument(d);
        v.setVersionNumber(1);
        v.setContent("Texte de " + code);
        v.setStatus(status);
        v.setAuthorId(UUID.randomUUID());
        if (status == VersionStatus.PUBLISHED) {
            v.setPublishedAt(Instant.now());
        }
        d.getVersions().add(v);
        d = documents.save(d);
        UUID versionId = d.getVersions().get(0).getId();
        if (status == VersionStatus.PUBLISHED) {
            d.setCurrentVersionId(versionId);
            documents.save(d);
        }
        return versionId;
    }

    @Test
    void only_the_current_published_version_of_the_tenant_is_pending_until_it_is_fed() {
        UUID tenant = UUID.randomUUID();
        UUID published = document(tenant, "PR-RAG-010", VersionStatus.PUBLISHED);
        document(tenant, "PR-RAG-011", VersionStatus.DRAFT);
        document(UUID.randomUUID(), "PR-RAG-012", VersionStatus.PUBLISHED);

        Instant now = Instant.now();
        List<DocumentVersion> pending = due(tenant, now);
        assertThat(pending).extracting(DocumentVersion::getId).containsExactly(published);
        assertThat(pending.get(0).getDocument().getCode()).isEqualTo("PR-RAG-010");
        assertThat(query.findPublishedLabels(tenant, List.of(published), VersionStatus.PUBLISHED, DocumentStatus.ACTIVE))
                .singleElement().satisfies(l -> {
                    assertThat(l.getVersionId()).isEqualTo(published);
                    assertThat(l.getCode()).isEqualTo("PR-RAG-010");
                    assertThat(l.getTitle()).isEqualTo("Titre PR-RAG-010");
                });
        assertThat(query.findPublishedLabels(UUID.randomUUID(), List.of(published), VersionStatus.PUBLISHED,
                DocumentStatus.ACTIVE)).isEmpty();

        // Un échec : écartée jusqu'à son échéance, reproposée ensuite.
        ProcedureRagIngestionJpaEntity row = new ProcedureRagIngestionJpaEntity(UUID.randomUUID(), tenant, published);
        row.failed(now, now.plusSeconds(900));
        ingestions.save(row);
        assertThat(due(tenant, now)).isEmpty();
        assertThat(due(tenant, now.plusSeconds(901))).extracting(DocumentVersion::getId).containsExactly(published);

        // Tentatives épuisées : plus jamais reproposée.
        row = ingestions.findByTenantIdAndDocumentVersionId(tenant, published).orElseThrow();
        for (int i = 1; i < GedRagFeeder.MAX_ATTEMPTS; i++) {
            row.failed(now, now);
        }
        ingestions.save(row);
        assertThat(due(tenant, now.plusSeconds(86_400))).isEmpty();

        // Versée : plus jamais reproposée, et l'empreinte est gardée.
        row = ingestions.findByTenantIdAndDocumentVersionId(tenant, published).orElseThrow();
        row.ingested("a".repeat(64), now);
        ingestions.save(row);
        assertThat(ingestions.findByTenantIdAndDocumentVersionId(tenant, published)).get()
                .satisfies(r -> {
                    assertThat(r.getStatus()).isEqualTo("INGESTED");
                    assertThat(r.getContentSha256()).isEqualTo("a".repeat(64));
                    assertThat(r.getNextAttemptAt()).isNull();
                });
        assertThat(due(tenant, now.plusSeconds(86_400))).isEmpty();
    }

    private List<DocumentVersion> due(UUID tenant, Instant now) {
        return query.findDueForIngestion(tenant, VersionStatus.PUBLISHED, DocumentStatus.ACTIVE, now,
                GedRagFeeder.MAX_ATTEMPTS, PageRequest.of(0, 50));
    }
}
