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
 * comprise) : seule la version publiée en vigueur d'un document actif du client est
 * à verser, et une fois versée elle ne l'est plus.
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

        List<DocumentVersion> pending = query.findPublishedNotIngested(tenant, VersionStatus.PUBLISHED,
                DocumentStatus.ACTIVE, PageRequest.of(0, 50));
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

        ingestions.recordAll(List.of(new ProcedureRagIngestionJpaEntity(UUID.randomUUID(), tenant, published,
                "a".repeat(64), Instant.now())));

        assertThat(query.findPublishedNotIngested(tenant, VersionStatus.PUBLISHED, DocumentStatus.ACTIVE,
                PageRequest.of(0, 50))).isEmpty();
    }
}
