package com.openlab.qualitos.quality.pdca.infrastructure;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.nonconformity.storage.ObjectStorage;
import com.openlab.qualitos.quality.pdca.application.PdcaDto;
import com.openlab.qualitos.quality.pdca.application.PdcaService;
import com.openlab.qualitos.quality.pdca.application.PdcaStepEvidenceService;
import com.openlab.qualitos.quality.pdca.domain.ActDecision;
import com.openlab.qualitos.quality.pdca.domain.MeasureResult;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleNotFoundException;
import com.openlab.qualitos.quality.pdca.domain.PdcaPhase;
import com.openlab.qualitos.quality.pdca.domain.PdcaStateException;
import com.openlab.qualitos.quality.pdca.domain.StepContent;
import com.openlab.qualitos.quality.pdca.domain.StepStatus;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

/**
 * Le panneau d'étape sur un vrai PostgreSQL, schéma posé par Flyway (V206) : la
 * base H2 des autres tests ne rejoue pas les migrations et ne dit rien du verrou.
 */
@SpringBootTest
@ActiveProfiles("test")
@Tag("migration")
@Testcontainers(disabledWithoutDocker = true)
class PdcaStepPanelOnPostgresTest {

    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine")
            .withStartupTimeout(Duration.ofMinutes(5));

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

    private static final LocalDate DAY = LocalDate.of(2027, 1, 15);
    private static final byte[] PDF = "%PDF-1.7 contenu".getBytes();

    @Autowired PdcaService service;
    @Autowired PdcaStepEvidenceService evidences;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean ObjectStorage storage;

    private final UUID tenant = UUID.randomUUID();
    private final UUID person = UUID.randomUUID();
    private UUID cycle;

    @BeforeEach
    void ouvrirUnCycle() {
        TenantContext.setTenantId(tenant.toString());
        cycle = tx(() -> service.createCycle(new PdcaDto.CreateCycleRequest("Rebuts", null, person)).id());
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    private <T> T tx(Supplier<T> action) {
        return new TransactionTemplate(transactions).execute(status -> action.get());
    }

    private UUID step(PdcaPhase phase) {
        return tx(() -> service.addStep(cycle,
                new PdcaDto.StepRequest("Étape", null, phase, null, null, null)).id());
    }

    private PdcaDto.StepResponse saveAndReload(PdcaPhase phase, StepContent content) {
        UUID id = step(phase);
        tx(() -> service.editStep(cycle, id,
                new PdcaDto.StepEdit(null, StepStatus.DONE, person, DAY, content)));
        PdcaDto.StepResponse read = tx(() -> service.findById(cycle)).steps().stream()
                .filter(s -> s.id().equals(id)).findFirst().orElseThrow();
        assertThat(read.status()).isEqualTo(StepStatus.DONE);
        assertThat(read.assigneeId()).isEqualTo(person);
        assertThat(read.dueDate()).isEqualTo(DAY);
        return read;
    }

    @Test
    void chaque_phase_s_enregistre_et_se_relit() {
        PdcaDto.StepResponse plan = saveAndReload(PdcaPhase.PLAN,
                new StepContent("Pièce bridée", "À confirmer", null, null, null, null, null, null, null, null));
        assertThat(plan.mainCause()).isEqualTo("Pièce bridée");
        assertThat(plan.comments()).isEqualTo("À confirmer");
        assertThat(plan.result()).isNull();

        PdcaDto.StepResponse action = saveAndReload(PdcaPhase.DO,
                new StepContent(null, null, "Détrompeur posé", DAY, null, null, null, null, null, null));
        assertThat(action.actionTaken()).isEqualTo("Détrompeur posé");
        assertThat(action.implementedOn()).isEqualTo(DAY);

        PdcaDto.StepResponse check = saveAndReload(PdcaPhase.CHECK, new StepContent(null, "Six semaines", null, null,
                new BigDecimal("1.4"), new BigDecimal("1.0"), new BigDecimal("1.0"), "%", null, null));
        assertThat(check.baselineValue()).isEqualByComparingTo("1.4");
        assertThat(check.targetValue()).isEqualByComparingTo("1.0");
        assertThat(check.measuredValue()).isEqualByComparingTo("1.0");
        assertThat(check.measureUnit()).isEqualTo("%");
        assertThat(check.comments()).isEqualTo("Six semaines");
        assertThat(check.result()).isEqualTo(MeasureResult.REACHED);

        PdcaDto.StepResponse act = saveAndReload(PdcaPhase.ACT, new StepContent(null, null, null, null, null, null,
                null, null, ActDecision.ABANDON, "Clore l'essai"));
        assertThat(act.actDecision()).isEqualTo(ActDecision.ABANDON);
        assertThat(act.followUp()).isEqualTo("Clore l'essai");
    }

    @Test
    void ce_qu_on_vide_est_vraiment_efface() {
        UUID id = saveAndReload(PdcaPhase.PLAN,
                new StepContent("Pièce bridée", null, null, null, null, null, null, null, null, null)).id();

        tx(() -> service.editStep(cycle, id,
                new PdcaDto.StepEdit(null, StepStatus.PENDING, null, null, StepContent.EMPTY)));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM pdca_steps WHERE id = ? AND main_cause IS NULL "
                + "AND assignee_id IS NULL AND due_date IS NULL", Integer.class, id)).isEqualTo(1);
    }

    @Test
    void un_autre_client_ne_trouve_pas_l_etape() {
        UUID id = step(PdcaPhase.PLAN);
        TenantContext.setTenantId(UUID.randomUUID().toString());

        assertThatThrownBy(() -> tx(() -> service.editStep(cycle, id,
                new PdcaDto.StepEdit(null, StepStatus.DONE, null, null, StepContent.EMPTY))))
                .isInstanceOf(PdcaCycleNotFoundException.class);
    }

    @Test
    void deux_depots_simultanes_sur_une_etape_a_quatre_pieces_un_seul_passe() throws Exception {
        UUID id = step(PdcaPhase.DO);
        for (int i = 0; i < 4; i++) {
            upload(id);
        }
        // Le premier dépôt reste ouvert assez longtemps pour que le second compte pendant ce temps.
        doAnswer(inv -> {
            Thread.sleep(1500);
            return null;
        }).when(storage).put(anyString(), anyString(), any());

        CountDownLatch start = new CountDownLatch(1);
        List<Object> outcomes = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<Object>> running = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                running.add(pool.submit(() -> {
                    TenantContext.setTenantId(tenant.toString());
                    try {
                        start.await();
                        return upload(id);
                    } catch (PdcaStateException refused) {
                        return refused;
                    } finally {
                        TenantContext.clear();
                    }
                }));
            }
            start.countDown();
            for (Future<Object> f : running) {
                outcomes.add(f.get());
            }
        }

        assertThat(outcomes).filteredOn(o -> o instanceof PdcaStateException).hasSize(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM pdca_step_evidences WHERE step_id = ?",
                Integer.class, id)).isEqualTo(5);
    }

    /** Avancer pendant qu'un autre rouvre l'étape : l'avancée attend, puis juge l'étape rouverte. */
    @Test
    void avancer_attend_la_saisie_en_cours_et_voit_l_etape_rouverte() throws Exception {
        UUID id = step(PdcaPhase.PLAN);
        edit(id, StepStatus.DONE);
        CountDownLatch reopened = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<?> editing = pool.submit(() -> {
                TenantContext.setTenantId(tenant.toString());
                try {
                    return tx(() -> {
                        service.editStep(cycle, id,
                                new PdcaDto.StepEdit(null, StepStatus.PENDING, null, null, StepContent.EMPTY));
                        reopened.countDown();
                        pause(1500);
                        return null;
                    });
                } finally {
                    TenantContext.clear();
                }
            });
            reopened.await();
            assertThatThrownBy(() -> tx(() -> service.advanceCycle(cycle)))
                    .isInstanceOf(PdcaStateException.class);
            editing.get();
        }

        assertThat(jdbc.queryForObject("SELECT status FROM pdca_cycles WHERE id = ?", String.class, cycle))
                .isEqualTo("PLAN");
    }

    private void edit(UUID stepId, StepStatus status) {
        tx(() -> service.editStep(cycle, stepId,
                new PdcaDto.StepEdit(null, status, null, null, StepContent.EMPTY)));
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private Object upload(UUID stepId) {
        return tx(() -> evidences.upload(cycle, stepId, "application/pdf", "constat.pdf", PDF, person));
    }

    /** Une étape et sa pièce posées AVANT la V206 se relisent après, sans reprise. */
    @Test
    void les_etapes_existantes_et_leur_piece_survivent_a_la_migration() {
        jdbc.execute("CREATE DATABASE avant_v206");
        DriverManagerDataSource before = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/avant_v206"),
                POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(before).locations("classpath:db/migration").target("205").load().migrate();
        JdbcTemplate old = new JdbcTemplate(before);
        UUID c = UUID.randomUUID();
        UUID s = UUID.randomUUID();
        old.update("INSERT INTO pdca_cycles (id, tenant_id, title, status, owner_id, created_at, updated_at) "
                + "VALUES (?, ?, 'Ancien', 'DO', ?, now(), now())", c, tenant, person);
        old.update("INSERT INTO pdca_steps (id, cycle_id, phase, title, description, status, created_at, updated_at) "
                + "VALUES (?, ?, 'DO', 'Ancienne étape', 'Texte', 'DONE', now(), now())", s, c);
        String insert = "INSERT INTO pdca_step_evidences (id, tenant_id, cycle_id, step_id, object_key, content_type, "
                + "size_bytes, created_at) VALUES (gen_random_uuid(), ?, ?, ?, ?, 'application/pdf', 42, now())";
        old.update(insert, tenant, c, s, "ancienne.pdf");

        Flyway.configure().dataSource(before).locations("classpath:db/migration").load().migrate();
        old.update(insert, tenant, c, s, "nouvelle.pdf");

        assertThat(old.queryForObject("SELECT title || '/' || description || '/' || status FROM pdca_steps "
                + "WHERE id = ? AND main_cause IS NULL", String.class, s)).isEqualTo("Ancienne étape/Texte/DONE");
        assertThat(old.queryForList("SELECT object_key FROM pdca_step_evidences WHERE step_id = ? "
                + "ORDER BY object_key", String.class, s)).containsExactly("ancienne.pdf", "nouvelle.pdf");
    }
}
