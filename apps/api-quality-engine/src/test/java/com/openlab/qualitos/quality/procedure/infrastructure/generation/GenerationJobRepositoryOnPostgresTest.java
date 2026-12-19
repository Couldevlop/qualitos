package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.procedure.domain.GenerationAlreadyRunningException;
import com.openlab.qualitos.quality.procedure.domain.GenerationFailure;
import com.openlab.qualitos.quality.procedure.domain.GenerationJob;
import com.openlab.qualitos.quality.procedure.domain.GenerationStatus;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStateException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Les générations sur un VRAI PostgreSQL, migrations Flyway jouées (V200 comprise) :
 * une seule tâche en cours par demandeur, le verrou optimiste, le balayage des
 * tâches échues et les contraintes de cohérence de la table.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class GenerationJobRepositoryOnPostgresTest {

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

    private static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");

    @Autowired
    private ProcedureGenerationJobJpaRepository jpa;
    @Autowired
    private PlatformTransactionManager transactions;

    private GenerationJobRepositoryAdapter adapter() {
        return new GenerationJobRepositoryAdapter(jpa);
    }

    private <T> T inTransaction(java.util.function.Supplier<T> work) {
        return new TransactionTemplate(transactions).execute(s -> work.get());
    }

    @Test
    void one_running_job_per_requester_within_a_tenant() {
        UUID tenant = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        GenerationJob first = inTransaction(() -> adapter().save(GenerationJob.start(UUID.randomUUID(), tenant,
                actor, NOW)));

        assertThatThrownBy(() -> inTransaction(() -> adapter().save(GenerationJob.start(UUID.randomUUID(), tenant,
                actor, NOW)))).isInstanceOf(GenerationAlreadyRunningException.class);
        // Un autre demandeur, ou le même chez un autre client, n'est pas retenu.
        inTransaction(() -> adapter().save(GenerationJob.start(UUID.randomUUID(), tenant, UUID.randomUUID(), NOW)));
        inTransaction(() -> adapter().save(GenerationJob.start(UUID.randomUUID(), UUID.randomUUID(), actor, NOW)));

        assertThat(adapter().findRunning(tenant, actor)).map(GenerationJob::id).contains(first.id());
        // Terminée, la tâche libère son demandeur.
        GenerationJob read = adapter().findById(tenant, first.id()).orElseThrow();
        read.fail(new GenerationFailure("procedure-ai-output", 502, "Réponse non exploitable."), NOW);
        inTransaction(() -> adapter().save(read));
        assertThat(adapter().findRunning(tenant, actor)).isEmpty();
        inTransaction(() -> adapter().save(GenerationJob.start(UUID.randomUUID(), tenant, actor, NOW)));
        assertThat(adapter().findById(UUID.randomUUID(), first.id())).isEmpty();
    }

    @Test
    void a_stale_copy_is_refused_and_the_result_is_kept() {
        UUID tenant = UUID.randomUUID();
        GenerationJob saved = inTransaction(() -> adapter().save(GenerationJob.start(UUID.randomUUID(), tenant,
                UUID.randomUUID(), NOW)));
        GenerationJob worker = adapter().findById(tenant, saved.id()).orElseThrow();
        GenerationJob reader = adapter().findById(tenant, saved.id()).orElseThrow();
        UUID procedure = UUID.randomUUID();
        worker.succeed(procedure, NOW.plusSeconds(91));
        inTransaction(() -> adapter().save(worker));

        reader.expireIfOverdue(NOW.plus(GenerationJob.MAX_DURATION).plusSeconds(1));
        assertThatThrownBy(() -> inTransaction(() -> adapter().save(reader)))
                .isInstanceOf(ProcedureStateException.class);

        GenerationJob kept = adapter().findById(tenant, saved.id()).orElseThrow();
        assertThat(kept.status()).isEqualTo(GenerationStatus.TERMINEE);
        assertThat(kept.procedureId()).isEqualTo(procedure);
        assertThat(kept.lockVersion()).isEqualTo(1);
    }

    @Test
    void the_sweep_fails_only_the_overdue_running_jobs() {
        UUID tenant = UUID.randomUUID();
        Instant old = NOW.minus(GenerationJob.MAX_DURATION).minusSeconds(60);
        GenerationJob orphan = inTransaction(() -> adapter().save(GenerationJob.start(UUID.randomUUID(), tenant,
                UUID.randomUUID(), old)));
        GenerationJob fresh = inTransaction(() -> adapter().save(GenerationJob.start(UUID.randomUUID(), tenant,
                UUID.randomUUID(), NOW)));

        int failed = inTransaction(() -> adapter().failOverdue(NOW));

        assertThat(failed).isGreaterThanOrEqualTo(1);
        GenerationJob swept = adapter().findById(tenant, orphan.id()).orElseThrow();
        assertThat(swept.status()).isEqualTo(GenerationStatus.ECHEC);
        assertThat(swept.failure()).isEqualTo(GenerationFailure.INTERRUPTED);
        assertThat(swept.finishedAt()).isEqualTo(NOW);
        assertThat(swept.lockVersion()).isEqualTo(1);
        assertThat(adapter().findById(tenant, fresh.id()).orElseThrow().running()).isTrue();
    }
}
