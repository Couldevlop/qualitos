package com.openlab.qualitos.quality.pdca.application;

import com.openlab.qualitos.quality.pdca.domain.PdcaPhase;
import com.openlab.qualitos.quality.pdca.domain.PdcaStateException;
import com.openlab.qualitos.quality.pdca.domain.PdcaStatus;
import com.openlab.qualitos.quality.pdca.domain.StepStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Chemin doré PDCA (roue de Deming) : création en PLAN, étape terminée, quatre
 * avancements jusqu'à COMPLETED, puis plus aucune transition.
 */
@DisplayName("PDCA — Golden Path (Deming PLAN→DO→CHECK→ACT→COMPLETED)")
class PdcaGoldenPathTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID OWNER = UUID.randomUUID();

    private final PdcaService service = new PdcaService(new InMemoryCycles(), () -> TENANT, Clock.systemUTC());

    @Test
    @DisplayName("create → step DONE → advance ×4 → COMPLETED (séquence verrouillée)")
    void goldenPath_fullDemingCycle() {
        PdcaDto.CycleResponse created = service.createCycle(
                new PdcaDto.CreateCycleRequest("Réduction des défauts soudure", "MVP", OWNER));
        assertThat(created.status()).isEqualTo(PdcaStatus.PLAN);
        assertThat(created.tenantId()).isEqualTo(TENANT);
        assertThat(created.completedAt()).isNull();

        PdcaDto.StepResponse step = service.addStep(created.id(),
                new PdcaDto.StepRequest("Analyser Pareto des défauts", "desc",
                        PdcaPhase.PLAN, StepStatus.DONE, OWNER, LocalDate.of(2027, 1, 7)));
        assertThat(step.phase()).isEqualTo(PdcaPhase.PLAN);
        assertThat(step.status()).isEqualTo(StepStatus.DONE);

        assertThat(service.advanceCycle(created.id()).status()).isEqualTo(PdcaStatus.DO);
        assertThat(service.advanceCycle(created.id()).status()).isEqualTo(PdcaStatus.CHECK);
        assertThat(service.advanceCycle(created.id()).status()).isEqualTo(PdcaStatus.ACT);
        PdcaDto.CycleResponse completed = service.advanceCycle(created.id());

        assertThat(completed.status()).isEqualTo(PdcaStatus.COMPLETED);
        assertThat(completed.completedAt()).isNotNull();
        assertThatThrownBy(() -> service.advanceCycle(created.id())).isInstanceOf(PdcaStateException.class);
    }

    @Test
    @DisplayName("invariant — étape PLAN non DONE bloque l'avancement (409 métier)")
    void goldenPath_pendingStepBlocksAdvance() {
        UUID id = service.createCycle(new PdcaDto.CreateCycleRequest("Cycle", null, OWNER)).id();
        service.addStep(id, new PdcaDto.StepRequest("Étape", null, PdcaPhase.PLAN, null, null, null));

        assertThatThrownBy(() -> service.advanceCycle(id))
                .isInstanceOf(PdcaStateException.class)
                .hasMessageContaining("DONE");
        assertThat(service.findById(id).status()).isEqualTo(PdcaStatus.PLAN);
    }
}
