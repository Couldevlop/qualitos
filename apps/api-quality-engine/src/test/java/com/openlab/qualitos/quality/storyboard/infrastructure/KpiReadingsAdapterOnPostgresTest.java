package com.openlab.qualitos.quality.storyboard.infrastructure;

import com.openlab.qualitos.quality.kpi.KpiDefinition;
import com.openlab.qualitos.quality.kpi.KpiDefinitionRepository;
import com.openlab.qualitos.quality.kpi.KpiDirection;
import com.openlab.qualitos.quality.kpi.KpiFrequency;
import com.openlab.qualitos.quality.kpi.KpiMeasurement;
import com.openlab.qualitos.quality.kpi.KpiMeasurementRepository;
import com.openlab.qualitos.quality.kpi.KpiStatus;
import com.openlab.qualitos.quality.storyboard.domain.KpiReading;
import com.openlab.qualitos.quality.storyboard.domain.StoryboardMonth;
import com.openlab.qualitos.quality.storyboard.domain.TrackedKpi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Les lectures du storyboard sur un VRAI PostgreSQL, schéma posé par Flyway : la
 * plage du mois (début inclus, fin exclue), l'ordre des relevés, le dernier relevé
 * d'avant, et le client porté par chaque requête.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class KpiReadingsAdapterOnPostgresTest {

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
        registre.add("spring.jpa.properties.hibernate.dialect",
                () -> "org.hibernate.dialect.PostgreSQLDialect");
        registre.add("spring.flyway.enabled", () -> "true");
        registre.add("spring.flyway.locations", () -> "classpath:db/migration");
        registre.add("spring.flyway.url", POSTGRES::getJdbcUrl);
        registre.add("spring.flyway.user", POSTGRES::getUsername);
        registre.add("spring.flyway.password", POSTGRES::getPassword);
        registre.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
                () -> "http://localhost:9999/realms/test");
    }

    @Autowired KpiDefinitionRepository definitions;
    @Autowired KpiMeasurementRepository measurements;
    @Autowired KpiReadingsAdapter adapter;

    private UUID tenant;
    private UUID kpi;

    @BeforeEach
    void unKpiReleveAutourDeMai() {
        tenant = UUID.randomUUID();
        kpi = definition(tenant, KpiStatus.ACTIVE);
        releve(tenant, kpi, "2026-03-01T00:00:00Z", "90");
        releve(tenant, kpi, "2026-04-30T23:59:59Z", "95");
        releve(tenant, kpi, "2026-05-01T00:00:00Z", "96");
        releve(tenant, kpi, "2026-05-15T00:00:00Z", "97");
        releve(tenant, kpi, "2026-06-01T00:00:00Z", "99");
    }

    @Test
    void laPlageDuMoisPrendLePremierJourEtLaissePasserLeSuivant() {
        StoryboardMonth mai = StoryboardMonth.parse("05/2026");

        assertThat(adapter.startingBetween(tenant, kpi, mai.start(), mai.end()))
                .extracting(KpiReading::value)
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("96"), new BigDecimal("97"));
    }

    @Test
    void leDernierReleveDAvantEstLePlusRecentCommenceAvant() {
        assertThat(adapter.latestStartBefore(tenant, kpi, Instant.parse("2026-05-01T00:00:00Z")))
                .contains(Instant.parse("2026-04-30T23:59:59Z"));
        assertThat(adapter.latestStartBefore(tenant, kpi, Instant.parse("2026-03-01T00:00:00Z"))).isEmpty();
    }

    @Test
    void unAutreClientNeVoitNiLeKpiNiSesReleves() {
        UUID autre = UUID.randomUUID();
        StoryboardMonth mai = StoryboardMonth.parse("05/2026");

        assertThat(adapter.find(autre, kpi)).isEmpty();
        assertThat(adapter.startingBetween(autre, kpi, mai.start(), mai.end())).isEmpty();
        assertThat(adapter.latestStartBefore(autre, kpi, mai.end())).isEmpty();
    }

    @Test
    void leKpiSeLitAvecSaCibleSonSensEtSonStatut() {
        TrackedKpi lu = adapter.find(tenant, kpi).orElseThrow();
        UUID brouillon = definition(tenant, KpiStatus.DRAFT);

        assertThat(lu.name()).isEqualTo("Taux de service");
        assertThat(lu.unit()).isEqualTo("%");
        assertThat(lu.direction()).isEqualTo(TrackedKpi.TargetDirection.LOWER_IS_BETTER);
        assertThat(lu.target()).isEqualByComparingTo("2");
        assertThat(lu.active()).isTrue();
        assertThat(lu.frequency()).isEqualTo("WEEKLY");
        assertThat(adapter.find(tenant, brouillon).orElseThrow().active()).isFalse();
        assertThat(adapter.find(tenant, UUID.randomUUID())).isEmpty();
    }

    private UUID definition(UUID client, KpiStatus status) {
        KpiDefinition d = new KpiDefinition();
        d.setTenantId(client);
        d.setCode("sb-" + UUID.randomUUID());
        d.setName("Taux de service");
        d.setUnit("%");
        d.setDirection(KpiDirection.LOWER_IS_BETTER);
        d.setFrequency(KpiFrequency.WEEKLY);
        d.setTargetValue(new BigDecimal("2"));
        d.setStatus(status);
        d.setCreatedBy(UUID.randomUUID());
        return definitions.save(d).getId();
    }

    private void releve(UUID client, UUID kpiId, String debut, String valeur) {
        KpiMeasurement m = new KpiMeasurement();
        m.setTenantId(client);
        m.setKpiId(kpiId);
        m.setPeriodStart(Instant.parse(debut));
        m.setPeriodEnd(Instant.parse(debut).plusSeconds(86_400));
        m.setValue(new BigDecimal(valeur));
        measurements.save(m);
    }
}
