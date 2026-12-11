package com.openlab.qualitos.quality.dmaic;

import org.junit.jupiter.api.BeforeEach;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Les filtres de la bibliotheque se COMBINENT, sur un vrai PostgreSQL.
 *
 * <p>Choisir un type ignorait le mecanisme. La requete unique porte des
 * parametres facultatifs : un parametre nul dont PostgreSQL ne saurait pas
 * deviner le type ferait tomber la requete entiere (42P18). H2 ne le voit pas,
 * d'ou ce banc sur le vrai serveur, page plus petite que le resultat pour que
 * la requete de decompte parte aussi.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class PokaYokeDeviceSearchOnPostgresTest {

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

    private UUID client;

    @BeforeEach
    void troisDispositifsDuClient() {
        client = UUID.randomUUID();
        dispositif("Gabarit capteur", PokaYokeType.DETECTION, PokaYokeMechanism.SENSOR);
        dispositif("Capteur de presence", PokaYokeType.DETECTION, PokaYokeMechanism.SENSOR);
        dispositif("Gabarit asymetrique", PokaYokeType.PREVENTION, PokaYokeMechanism.PHYSICAL_SHAPE);
        dispositif("Verrou capot", PokaYokeType.DETECTION, PokaYokeMechanism.INTERLOCK);
    }

    @Test
    void typeEtMecanismeSeCombinent() {
        assertThat(devices.searchVisible(client, PokaYokeType.DETECTION, PokaYokeMechanism.SENSOR,
                        "%py-test%", PageRequest.of(0, 1))
                .getTotalElements())
                .isEqualTo(2);
        assertThat(devices.searchVisible(client, PokaYokeType.PREVENTION, PokaYokeMechanism.SENSOR,
                        "%py-test%", PageRequest.of(0, 20))
                .getTotalElements())
                .isZero();
    }

    @Test
    void unFiltreNulNeFiltrePas() {
        assertThat(devices.searchVisible(client, null, null, "%py-test%", PageRequest.of(0, 1))
                .getTotalElements())
                .isEqualTo(4);
        assertThat(devices.searchVisible(client, PokaYokeType.DETECTION, null, null, PageRequest.of(0, 1))
                .getContent())
                .isNotEmpty();
    }

    @Test
    void leTexteCherchePartiellementDansLeNom() {
        assertThat(devices.searchVisible(client, null, null, "%gabarit%", PageRequest.of(0, 20))
                .getContent())
                .extracting(PokaYokeDevice::getName)
                .contains("Gabarit capteur", "Gabarit asymetrique")
                .doesNotContain("Verrou capot");
    }

    private void dispositif(String nom, PokaYokeType type, PokaYokeMechanism mecanisme) {
        PokaYokeDevice d = new PokaYokeDevice();
        d.setTenantId(client);
        d.setCode("PY-TEST-" + UUID.randomUUID().toString().substring(0, 8));
        d.setName(nom);
        d.setType(type);
        d.setMechanism(mecanisme);
        d.setSourceReference("Projet DMAIC - action 1");
        devices.save(d);
    }
}
