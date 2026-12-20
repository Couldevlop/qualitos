package com.openlab.qualitos.quality.auditlog;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * L'exclusion de types de ressource du journal d'audit, sur un VRAI PostgreSQL au
 * schéma posé par Flyway : la requête dérivée {@code NOT IN} se joue sur la table
 * réelle, avec son ordre par séquence et sa pagination.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class AuditEventExclusionOnPostgresTest {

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

    @Autowired AuditEventRepository events;
    @Autowired JdbcTemplate jdbc;

    static final Instant NOW = Instant.parse("2026-12-20T09:00:00Z").truncatedTo(ChronoUnit.MICROS);

    /** Le journal s'écrit en ajout seul : la ligne entre par une insertion, comme le service l'écrit. */
    void event(UUID tenant, long seq, String resourceType) {
        jdbc.update("""
                insert into audit_events (id, tenant_id, sequence_no, occurred_at, recorded_at, actor_type,
                                          actor_user_id, action, resource_type, resource_id, summary, integrity_hash)
                values (?,?,?,?,?,?,?,?,?,?,?,?)
                """, UUID.randomUUID(), tenant, seq, Timestamp.from(NOW.plusSeconds(seq)),
                Timestamp.from(NOW.plusSeconds(seq)), ActorType.USER.name(), UUID.randomUUID(),
                resourceType + ".created", resourceType, UUID.randomUUID(), "Événement " + seq,
                (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", ""));
    }

    @Test
    void les_types_exclus_ne_sortent_plus_et_l_ordre_reste_celui_de_la_sequence() {
        UUID tenant = UUID.randomUUID();
        event(tenant, 1, "procedure");
        event(tenant, 2, "capa_case");
        event(tenant, 3, "dmaic-resolution");
        event(tenant, 4, "standard-doc-dossier");
        event(tenant, 5, "capa_evidence");
        event(tenant, 6, "eightd_report");
        event(UUID.randomUUID(), 1, "procedure");

        Page<AuditEvent> page = events.findByTenantIdAndResourceTypeNotInOrderBySequenceNoDesc(tenant,
                List.of("capa_case", "capa_evidence", "dmaic-resolution"), PageRequest.of(0, 20));

        assertThat(page.getContent()).extracting(AuditEvent::getResourceType)
                .containsExactly("eightd_report", "standard-doc-dossier", "procedure");
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    @Test
    void la_pagination_compte_seulement_ce_qui_reste() {
        UUID tenant = UUID.randomUUID();
        for (long seq = 1; seq <= 5; seq++) {
            event(tenant, seq, seq % 2 == 0 ? "capa_case" : "procedure");
        }

        Page<AuditEvent> first = events.findByTenantIdAndResourceTypeNotInOrderBySequenceNoDesc(tenant,
                List.of("capa_case"), PageRequest.of(0, 2));

        assertThat(first.getContent()).extracting(AuditEvent::getSequenceNo).containsExactly(5L, 3L);
        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(first.getTotalPages()).isEqualTo(2);
    }
}
