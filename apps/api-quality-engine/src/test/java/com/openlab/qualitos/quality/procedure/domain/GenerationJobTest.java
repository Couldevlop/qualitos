package com.openlab.qualitos.quality.procedure.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.CREATOR;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.NOW;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.OTHER;
import static com.openlab.qualitos.quality.procedure.domain.ProcedureSamples.TENANT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** La tâche de génération, en JUnit nu : ses transitions, son échéance, son lecteur. */
class GenerationJobTest {

    private static final UUID ID = UUID.fromString("66666666-6666-6666-6666-666666666666");

    private static GenerationJob running() {
        return GenerationJob.start(ID, TENANT, CREATOR, NOW);
    }

    @Test
    void a_new_job_is_running_with_its_deadline() {
        GenerationJob j = running();
        assertThat(j.id()).isEqualTo(ID);
        assertThat(j.tenantId()).isEqualTo(TENANT);
        assertThat(j.requestedBy()).isEqualTo(CREATOR);
        assertThat(j.status()).isEqualTo(GenerationStatus.EN_COURS);
        assertThat(j.running()).isTrue();
        assertThat(j.startedAt()).isEqualTo(NOW);
        assertThat(j.deadline()).isEqualTo(NOW.plus(GenerationJob.MAX_DURATION));
        assertThat(j.procedureId()).isNull();
        assertThat(j.failure()).isNull();
        assertThat(j.finishedAt()).isNull();
        assertThat(j.lockVersion()).isZero();
    }

    @Test
    void a_job_succeeds_once_with_the_created_procedure() {
        GenerationJob j = running();
        UUID procedure = UUID.randomUUID();
        Instant end = NOW.plusSeconds(91);

        j.succeed(procedure, end);

        assertThat(j.status()).isEqualTo(GenerationStatus.TERMINEE);
        assertThat(j.running()).isFalse();
        assertThat(j.procedureId()).isEqualTo(procedure);
        assertThat(j.finishedAt()).isEqualTo(end);
        assertThatThrownBy(() -> j.succeed(procedure, end)).isInstanceOf(ProcedureStateException.class);
        assertThatThrownBy(() -> j.fail(GenerationFailure.INTERRUPTED, end))
                .isInstanceOf(ProcedureStateException.class);
        assertThatThrownBy(() -> running().succeed(null, end)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void a_job_fails_once_with_its_refusal() {
        GenerationJob j = running();
        GenerationFailure why = new GenerationFailure("procedure-ai-output", 502, "Réponse non exploitable.");

        j.fail(why, NOW);

        assertThat(j.status()).isEqualTo(GenerationStatus.ECHEC);
        assertThat(j.failure()).isEqualTo(why);
        assertThat(j.finishedAt()).isEqualTo(NOW);
        assertThatThrownBy(() -> j.fail(why, NOW)).isInstanceOf(ProcedureStateException.class);
        assertThatThrownBy(() -> running().fail(null, NOW)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void past_its_deadline_a_running_job_is_interrupted() {
        GenerationJob j = running();
        assertThat(j.expireIfOverdue(j.deadline())).isFalse();
        assertThat(j.running()).isTrue();

        Instant late = j.deadline().plusMillis(1);
        assertThat(j.expireIfOverdue(late)).isTrue();
        assertThat(j.failure()).isEqualTo(GenerationFailure.INTERRUPTED);
        assertThat(j.finishedAt()).isEqualTo(late);
        // Une tâche terminée n'expire plus.
        assertThat(j.expireIfOverdue(late.plusSeconds(60))).isFalse();
    }

    @Test
    void only_its_requester_reads_a_job() {
        assertThat(running().isRequestedBy(CREATOR)).isTrue();
        assertThat(running().isRequestedBy(OTHER)).isFalse();
    }

    @Test
    void a_stored_job_is_restored_as_is() {
        UUID procedure = UUID.randomUUID();
        GenerationJob j = GenerationJob.restore(ID, TENANT, CREATOR, GenerationStatus.TERMINEE, procedure, null,
                NOW, NOW.plusSeconds(5), NOW.plusSeconds(2), 3);
        assertThat(j.status()).isEqualTo(GenerationStatus.TERMINEE);
        assertThat(j.procedureId()).isEqualTo(procedure);
        assertThat(j.deadline()).isEqualTo(NOW.plusSeconds(5));
        assertThat(j.finishedAt()).isEqualTo(NOW.plusSeconds(2));
        assertThat(j.lockVersion()).isEqualTo(3);
        assertThatThrownBy(() -> GenerationJob.restore(null, TENANT, CREATOR, GenerationStatus.EN_COURS, null,
                null, NOW, NOW, null, 0)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void a_failure_has_a_type_and_a_bounded_detail() {
        assertThat(new GenerationFailure("x", 500, null).detail()).isEmpty();
        assertThat(new GenerationFailure("x", 500, "a".repeat(600)).detail()).hasSize(GenerationFailure.DETAIL_MAX);
        assertThat(new GenerationFailure("x", 500, "court").detail()).isEqualTo("court");
        assertThatThrownBy(() -> new GenerationFailure(" ", 500, "d")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GenerationFailure(null, 500, "d")).isInstanceOf(NullPointerException.class);
        assertThat(GenerationFailure.INTERRUPTED.type()).isEqualTo("procedure-generation-interrupted");
    }

    @Test
    void the_refusals_say_what_happened() {
        assertThat(new GenerationAlreadyRunningException()).hasMessageContaining("déjà en cours");
        assertThat(new GenerationJobNotFoundException(ID)).hasMessageContaining(ID.toString());
    }
}
