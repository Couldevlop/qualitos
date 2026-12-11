package com.openlab.qualitos.quality.dmaic;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Modifier ou retirer un detrompeur ne charge QUE la bibliotheque du client.
 *
 * <p>La lecture {@code findVisibleById} rend aussi le catalogue partage
 * ({@code tenant_id} nul) : s'en servir pour ecrire laisserait un client
 * modifier le catalogue de tous. La lecture d'ecriture, elle, ne rend que le
 * dispositif du client, et rien d'un autre client.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class PokaYokeLibraryOnPostgresTest {

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17-alpine");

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

    @Autowired
    private PokaYokeDeviceRepository devices;

    @Autowired
    private PokaYokeAssignmentRepository assignments;

    @Test
    void laLectureDEcritureNeRendQueLeDispositifDuClient() {
        UUID client = UUID.randomUUID();
        UUID autre = UUID.randomUUID();
        PokaYokeDevice partage = dispositif(null);
        PokaYokeDevice sien = dispositif(client);
        PokaYokeDevice dAutrui = dispositif(autre);

        assertThat(devices.findByIdAndTenantId(sien.getId(), client)).isPresent();
        assertThat(devices.findByIdAndTenantId(partage.getId(), client)).isEmpty();
        assertThat(devices.findByIdAndTenantId(dAutrui.getId(), client)).isEmpty();
        // Le catalogue partage reste lisible : c'est l'ecriture qui le refuse.
        assertThat(devices.findVisibleById(partage.getId(), client)).isPresent();
    }

    @Test
    void unDispositifSansAffectationNEstPasDeploye() {
        PokaYokeDevice sien = dispositif(UUID.randomUUID());

        assertThat(assignments.existsByDeviceId(sien.getId())).isFalse();
    }

    private PokaYokeDevice dispositif(UUID tenant) {
        PokaYokeDevice d = new PokaYokeDevice();
        d.setTenantId(tenant);
        d.setCode("PY-T-" + UUID.randomUUID().toString().substring(0, 8));
        d.setName("Gabarit");
        d.setType(PokaYokeType.PREVENTION);
        d.setMechanism(PokaYokeMechanism.PHYSICAL_SHAPE);
        d.setSourceReference(tenant == null ? null : "Projet DMAIC - action 1");
        return devices.save(d);
    }
}
