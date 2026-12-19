package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.procedure.domain.GenerationAlreadyRunningException;
import com.openlab.qualitos.quality.procedure.domain.GenerationFailure;
import com.openlab.qualitos.quality.procedure.domain.GenerationJob;
import com.openlab.qualitos.quality.procedure.domain.GenerationStatus;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStateException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** La traduction des refus de la base et la correspondance ligne / tâche, sans base. */
class GenerationJobRepositoryAdapterTest {

    private static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ACTOR = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");

    private final ProcedureGenerationJobJpaRepository jpa = mock(ProcedureGenerationJobJpaRepository.class);
    private final GenerationJobRepositoryAdapter adapter = new GenerationJobRepositoryAdapter(jpa);

    private static ProcedureGenerationJobJpaEntity row(GenerationJob j, long version) {
        ProcedureGenerationJobJpaEntity e = new ProcedureGenerationJobJpaEntity();
        e.setId(j.id());
        e.setTenantId(j.tenantId());
        e.setRequestedBy(j.requestedBy());
        e.setStatus(j.status().name());
        e.setStartedAt(j.startedAt());
        e.setDeadlineAt(j.deadline());
        e.setLockVersion(version);
        return e;
    }

    @Test
    void a_second_running_job_of_the_same_requester_is_refused() {
        GenerationJob j = GenerationJob.start(UUID.randomUUID(), TENANT, ACTOR, NOW);
        when(jpa.findByIdAndTenantId(j.id(), TENANT)).thenReturn(Optional.empty());
        when(jpa.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uq_procedure_generation_jobs"));
        assertThatThrownBy(() -> adapter.save(j)).isInstanceOf(GenerationAlreadyRunningException.class);
    }

    @Test
    void an_integrity_error_on_an_update_is_not_disguised() {
        GenerationJob j = GenerationJob.start(UUID.randomUUID(), TENANT, ACTOR, NOW);
        when(jpa.findByIdAndTenantId(j.id(), TENANT)).thenReturn(Optional.of(row(j, 0)));
        when(jpa.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("ck"));
        assertThatThrownBy(() -> adapter.save(j)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void a_job_changed_since_it_was_read_is_refused() {
        GenerationJob j = GenerationJob.start(UUID.randomUUID(), TENANT, ACTOR, NOW);
        when(jpa.findByIdAndTenantId(j.id(), TENANT)).thenReturn(Optional.of(row(j, 1)));
        assertThatThrownBy(() -> adapter.save(j)).isInstanceOf(ProcedureStateException.class);

        when(jpa.findByIdAndTenantId(j.id(), TENANT)).thenReturn(Optional.of(row(j, 0)));
        when(jpa.saveAndFlush(any())).thenThrow(new OptimisticLockingFailureException("concurrent"));
        assertThatThrownBy(() -> adapter.save(j)).isInstanceOf(ProcedureStateException.class);
    }

    @Test
    void a_failed_job_is_written_and_read_back_with_its_refusal() {
        GenerationJob j = GenerationJob.start(UUID.randomUUID(), TENANT, ACTOR, NOW);
        j.fail(new GenerationFailure("ai-gateway-unavailable", 502, "Panne"), NOW.plusSeconds(3));
        when(jpa.findByIdAndTenantId(j.id(), TENANT)).thenReturn(Optional.of(row(j, 0)));
        when(jpa.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        GenerationJob saved = adapter.save(j);

        assertThat(saved.status()).isEqualTo(GenerationStatus.ECHEC);
        assertThat(saved.failure()).isEqualTo(new GenerationFailure("ai-gateway-unavailable", 502, "Panne"));
        assertThat(saved.finishedAt()).isEqualTo(NOW.plusSeconds(3));
    }

    @Test
    void a_row_without_status_code_or_version_reads_as_zero() {
        GenerationJob j = GenerationJob.start(UUID.randomUUID(), TENANT, ACTOR, NOW);
        ProcedureGenerationJobJpaEntity e = row(j, 0);
        e.setLockVersion(null);
        e.setStatus("ECHEC");
        e.setErrorType("procedure-generation-failed");
        e.setFinishedAt(NOW);
        GenerationJob read = GenerationJobRepositoryAdapter.toDomain(e);
        assertThat(read.lockVersion()).isZero();
        assertThat(read.failure().status()).isZero();
        assertThat(read.failure().detail()).isEmpty();
    }

    @Test
    void the_sweep_fails_the_overdue_jobs_with_the_interruption() {
        GenerationFailure f = GenerationFailure.INTERRUPTED;
        when(jpa.failOverdue("EN_COURS", "ECHEC", f.type(), f.status(), f.detail(), NOW)).thenReturn(2);
        assertThat(adapter.failOverdue(NOW)).isEqualTo(2);
    }

    @Test
    void the_running_job_of_a_requester_is_looked_up_by_its_status() {
        GenerationJob j = GenerationJob.start(UUID.randomUUID(), TENANT, ACTOR, NOW);
        when(jpa.findByTenantIdAndRequestedByAndStatus(eq(TENANT), eq(ACTOR), eq("EN_COURS")))
                .thenReturn(Optional.of(row(j, 0)));
        assertThat(adapter.findRunning(TENANT, ACTOR)).map(GenerationJob::id).contains(j.id());
    }
}
