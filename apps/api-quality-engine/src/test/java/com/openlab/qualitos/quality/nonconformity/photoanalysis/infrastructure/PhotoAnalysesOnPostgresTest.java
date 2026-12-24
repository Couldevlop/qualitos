package com.openlab.qualitos.quality.nonconformity.photoanalysis.infrastructure;

import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysis;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisFailure;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisStatus;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoDefect;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoReading;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Les analyses de photos sur un VRAI PostgreSQL, schéma posé par Flyway (V204) : ses
 * contrôles, l'unicité de l'analyse en cours et la suppression avec la photo n'existent
 * pas sur la base H2 des autres tests.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class PhotoAnalysesOnPostgresTest {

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

    @Autowired PhotoAnalysisRepositoryAdapter analyses;
    @Autowired JdbcTemplate jdbc;

    static final Instant NOW = Instant.parse("2026-12-24T09:00:00Z");
    static final PhotoReading READING = new PhotoReading("Une bielle",
            List.of(new PhotoDefect("Fissure", "bord gauche", "Ligne sombre", 70)));

    final UUID tenant = UUID.randomUUID();
    final UUID nc = UUID.randomUUID();

    UUID photo() {
        jdbc.update("""
                INSERT INTO non_conformities (id, tenant_id, reference, title, category, severity, detected_at,
                    created_at, updated_at) VALUES (?, ?, ?, 'Bielle fissurée', 'PRODUCT', 'MAJOR', now(), now(), now())
                ON CONFLICT (id) DO NOTHING""", nc, tenant, "NC-" + nc.toString().substring(0, 8));
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO nc_photos (id, tenant_id, nc_id, object_key, content_type, size_bytes) "
                + "VALUES (?, ?, ?, ?, 'image/jpeg', 3)", id, tenant, nc, "cle/" + id);
        return id;
    }

    PhotoAnalysis start(UUID photo, Instant at) {
        return PhotoAnalysis.start(UUID.randomUUID(), tenant, nc, photo, UUID.randomUUID(), at);
    }

    @Test
    void une_analyse_s_ecrit_aboutit_et_se_relit_pour_son_seul_client() {
        UUID photo = photo();
        PhotoAnalysis a = analyses.save(start(photo, NOW));
        assertThat(analyses.findRunning(tenant, photo)).isPresent();

        a.complete(READING, NOW.plusSeconds(80));
        analyses.save(a);

        PhotoAnalysis read = analyses.findById(tenant, a.getId()).orElseThrow();
        assertThat(read.getStatus()).isEqualTo(PhotoAnalysisStatus.DONE);
        assertThat(read.getReading()).isEqualTo(READING);
        assertThat(read.getFinishedAt()).isEqualTo(NOW.plusSeconds(80));
        assertThat(analyses.findRunning(tenant, photo)).isEmpty();
        assertThat(analyses.findById(UUID.randomUUID(), a.getId())).isEmpty();
        assertThat(analyses.findByNc(UUID.randomUUID(), nc)).isEmpty();
    }

    @Test
    void chaque_raison_d_echec_passe_les_controles_du_schema() {
        UUID photo = photo();
        for (PhotoAnalysisFailure why : PhotoAnalysisFailure.values()) {
            PhotoAnalysis a = start(photo, NOW);
            a.fail(why, NOW.plusSeconds(1));
            assertThat(analyses.save(a).getFailure()).isEqualTo(why);
        }
    }

    @Test
    void une_seule_analyse_en_cours_par_photo_et_la_plus_recente_d_abord() {
        UUID photo = photo();
        PhotoAnalysis first = analyses.save(start(photo, NOW));
        PhotoAnalysis second = start(photo, NOW.plusSeconds(5));
        assertThatThrownBy(() -> analyses.save(second)).isInstanceOf(DataIntegrityViolationException.class);

        first.fail(PhotoAnalysisFailure.ERROR, NOW.plusSeconds(2));
        analyses.save(first);
        analyses.save(second);
        assertThat(analyses.findByNc(tenant, nc)).extracting(PhotoAnalysis::getId)
                .containsExactly(second.getId(), first.getId());
    }

    @Test
    void la_photo_supprimee_emporte_ses_analyses() {
        UUID photo = photo();
        PhotoAnalysis a = analyses.save(start(photo, NOW));
        jdbc.update("DELETE FROM nc_photos WHERE id = ?", photo);
        assertThat(analyses.findById(tenant, a.getId())).isEmpty();
    }

    @Test
    void l_analyse_d_un_autre_client_ne_se_reecrit_pas() {
        PhotoAnalysis a = analyses.save(start(photo(), NOW));
        PhotoAnalysis stolen = PhotoAnalysis.start(a.getId(), UUID.randomUUID(), nc, a.getPhotoId(),
                UUID.randomUUID(), NOW);
        assertThatThrownBy(() -> analyses.save(stolen)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void des_defauts_illisibles_en_base_se_disent() {
        PhotoAnalysis a = start(photo(), NOW);
        a.complete(READING, NOW);
        analyses.save(a);
        jdbc.update("UPDATE nc_photo_analyses SET defects = 'x' WHERE id = ?", a.getId());
        UUID id = a.getId();
        assertThatThrownBy(() -> analyses.findById(tenant, id)).isInstanceOf(IllegalStateException.class);
    }
}
