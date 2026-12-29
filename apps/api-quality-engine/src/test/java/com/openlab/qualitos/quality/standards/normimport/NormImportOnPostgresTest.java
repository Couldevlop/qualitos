package com.openlab.qualitos.quality.standards.normimport;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le même parcours sur un VRAI PostgreSQL, schéma posé par Flyway : le profil {@code test}
 * bâtit H2 depuis les entités, la migration V207 n'y tourne pas.
 */
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class NormImportOnPostgresTest extends NormImportFlowTest {

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @DynamicPropertySource
    static void onTheRealServer(DynamicPropertyRegistry registry) {
        POSTGRES.start();
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration");
        registry.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registry.add("spring.flyway.user", POSTGRES::getUsername);
        registry.add("spring.flyway.password", POSTGRES::getPassword);
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> "http://localhost:9999/realms/test");
    }

    @Autowired JdbcTemplate jdbc;

    @Test
    void les_normes_livrees_restent_ouvertes_a_l_IA_et_leur_code_reste_reserve() throws Exception {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM standards WHERE owner_tenant_id IS NULL"
                + " AND (NOT ai_text_allowed OR imported_at IS NOT NULL)", Integer.class)).isZero();
        assertThat(service.preview(file("ISO-9001")).importable()).isFalse();
    }
}
