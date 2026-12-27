package com.openlab.qualitos.quality.pdca.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Les règles de la roue, sans Spring ni base, à une heure choisie. */
class PdcaCycleTest {

    private static final Instant OPENED = Instant.parse("2026-12-01T08:00:00Z");
    private static final Instant LATER = Instant.parse("2026-12-20T09:30:00Z");
    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID OWNER = UUID.randomUUID();

    private static PdcaCycle cycle(PdcaStatus status, PdcaStep... steps) {
        return PdcaCycle.rehydrate(UUID.randomUUID(), TENANT, "Rebuts ligne B", null, status, OWNER,
                OPENED, OPENED, null, List.of(steps));
    }

    private static PdcaStep step(PdcaPhase phase, StepStatus status) {
        return PdcaStep.rehydrate(UUID.randomUUID(),
                new PdcaStep.Draft(phase, "Étape", "Description", status, null, null), StepContent.EMPTY, OPENED, OPENED);
    }

    @Test
    void un_cycle_s_ouvre_en_PLAN_sans_etape_a_l_heure_donnee() {
        PdcaCycle c = PdcaCycle.open(TENANT, "Rebuts", "Ligne B", OWNER, OPENED);

        assertThat(c.getStatus()).isEqualTo(PdcaStatus.PLAN);
        assertThat(c.getTenantId()).isEqualTo(TENANT);
        assertThat(c.getTitle()).isEqualTo("Rebuts");
        assertThat(c.getDescription()).isEqualTo("Ligne B");
        assertThat(c.getOwnerId()).isEqualTo(OWNER);
        assertThat(c.getCreatedAt()).isEqualTo(OPENED);
        assertThat(c.getUpdatedAt()).isEqualTo(OPENED);
        assertThat(c.getCompletedAt()).isNull();
        assertThat(c.getSteps()).isEmpty();
    }

    @Test
    void la_roue_tourne_de_PLAN_a_COMPLETED_et_date_la_cloture() {
        PdcaCycle c = cycle(PdcaStatus.PLAN);

        c.advance(LATER);
        assertThat(c.getStatus()).isEqualTo(PdcaStatus.DO);
        assertThat(c.getUpdatedAt()).isEqualTo(LATER);
        assertThat(c.getCompletedAt()).isNull();
        c.advance(LATER);
        assertThat(c.getStatus()).isEqualTo(PdcaStatus.CHECK);
        c.advance(LATER);
        assertThat(c.getStatus()).isEqualTo(PdcaStatus.ACT);
        c.advance(LATER);
        assertThat(c.getStatus()).isEqualTo(PdcaStatus.COMPLETED);
        assertThat(c.getCompletedAt()).isEqualTo(LATER);
    }

    @Test
    void une_etape_non_terminee_de_la_phase_en_cours_bloque_l_avancement() {
        PdcaCycle c = cycle(PdcaStatus.PLAN, step(PdcaPhase.PLAN, StepStatus.DONE),
                step(PdcaPhase.PLAN, StepStatus.IN_PROGRESS));

        assertThatThrownBy(() -> c.advance(LATER)).isInstanceOf(PdcaStateException.class)
                .hasMessage("All steps in phase PLAN must be DONE before advancing");
        assertThat(c.getStatus()).isEqualTo(PdcaStatus.PLAN);
    }

    @Test
    void une_etape_d_une_autre_phase_ne_bloque_pas() {
        PdcaCycle c = cycle(PdcaStatus.PLAN, step(PdcaPhase.PLAN, StepStatus.DONE),
                step(PdcaPhase.DO, StepStatus.PENDING));

        c.advance(LATER);

        assertThat(c.getStatus()).isEqualTo(PdcaStatus.DO);
    }

    @Test
    void un_cycle_clos_n_avance_plus() {
        assertThatThrownBy(() -> cycle(PdcaStatus.COMPLETED).advance(LATER))
                .isInstanceOf(PdcaStateException.class).hasMessage("Cycle is already completed");
        assertThatThrownBy(() -> cycle(PdcaStatus.CANCELLED).advance(LATER))
                .isInstanceOf(PdcaStateException.class).hasMessage("Cancelled cycle cannot advance");
    }

    @Test
    void un_cycle_en_cours_s_annule_une_seule_fois_et_jamais_une_fois_termine() {
        PdcaCycle c = cycle(PdcaStatus.DO);
        c.cancel(LATER);
        assertThat(c.getStatus()).isEqualTo(PdcaStatus.CANCELLED);
        assertThat(c.getUpdatedAt()).isEqualTo(LATER);

        assertThatThrownBy(() -> c.cancel(LATER))
                .isInstanceOf(PdcaStateException.class).hasMessage("Cycle is already cancelled");
        assertThatThrownBy(() -> cycle(PdcaStatus.COMPLETED).cancel(LATER))
                .isInstanceOf(PdcaStateException.class).hasMessage("Completed cycle cannot be cancelled");
    }

    @Test
    void une_etape_ajoutee_sans_statut_est_en_attente() {
        PdcaCycle c = cycle(PdcaStatus.PLAN);

        PdcaStep s = c.addStep(new PdcaStep.Draft(PdcaPhase.DO, "Détrompeur", null, null, OWNER,
                LocalDate.of(2027, 1, 15)), LATER);

        assertThat(c.getSteps()).containsExactly(s);
        assertThat(s.getId()).isNull();
        assertThat(s.getPhase()).isEqualTo(PdcaPhase.DO);
        assertThat(s.getStatus()).isEqualTo(StepStatus.PENDING);
        assertThat(s.getAssigneeId()).isEqualTo(OWNER);
        assertThat(s.getDueDate()).isEqualTo(LocalDate.of(2027, 1, 15));
        assertThat(s.getCreatedAt()).isEqualTo(LATER);
        assertThat(s.getUpdatedAt()).isEqualTo(LATER);
    }

    @Test
    void une_modification_partielle_laisse_les_champs_nuls_intacts() {
        PdcaStep s = step(PdcaPhase.PLAN, StepStatus.PENDING);

        s.patch(new PdcaStep.Patch(null, null, null, null, null), LATER);
        assertThat(s.getTitle()).isEqualTo("Étape");
        assertThat(s.getDescription()).isEqualTo("Description");
        assertThat(s.getStatus()).isEqualTo(StepStatus.PENDING);

        s.patch(new PdcaStep.Patch("T", "D", StepStatus.DONE, OWNER, LocalDate.of(2027, 2, 1)), LATER);
        assertThat(s.getTitle()).isEqualTo("T");
        assertThat(s.getDescription()).isEqualTo("D");
        assertThat(s.getStatus()).isEqualTo(StepStatus.DONE);
        assertThat(s.getAssigneeId()).isEqualTo(OWNER);
        assertThat(s.getDueDate()).isEqualTo(LocalDate.of(2027, 2, 1));
        assertThat(s.getCreatedAt()).isEqualTo(OPENED);
        assertThat(s.getUpdatedAt()).isEqualTo(LATER);
    }

    @Test
    void une_etape_de_la_phase_en_cours_ne_se_supprime_pas() {
        PdcaStep active = step(PdcaPhase.DO, StepStatus.PENDING);
        PdcaStep past = step(PdcaPhase.PLAN, StepStatus.DONE);
        PdcaCycle c = cycle(PdcaStatus.DO, past, active);

        assertThatThrownBy(() -> c.removeStep(active.getId())).isInstanceOf(PdcaStateException.class)
                .hasMessage("Cannot delete a step belonging to the active phase DO");
        c.removeStep(past.getId());
        assertThat(c.getSteps()).containsExactly(active);
    }

    @Test
    void une_etape_inconnue_du_cycle_est_introuvable() {
        PdcaCycle c = cycle(PdcaStatus.DO, step(PdcaPhase.DO, StepStatus.PENDING));

        assertThatThrownBy(() -> c.requireStep(UUID.randomUUID())).isInstanceOf(PdcaStepNotFoundException.class);
        assertThatThrownBy(() -> c.removeStep(UUID.randomUUID())).isInstanceOf(PdcaStepNotFoundException.class);
    }

    @ParameterizedTest
    @EnumSource(value = PdcaStatus.class, names = {"PLAN", "DO", "CHECK", "ACT"})
    void un_cycle_vivant_accepte_des_preuves(PdcaStatus status) {
        assertThatCode(() -> cycle(status).requireOpenForEvidence()).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @EnumSource(value = PdcaStatus.class, names = {"COMPLETED", "CANCELLED"})
    void un_cycle_clos_ne_se_regarnit_plus(PdcaStatus status) {
        assertThatThrownBy(() -> cycle(status).requireOpenForEvidence()).isInstanceOf(PdcaStateException.class)
                .hasMessage("Cannot change evidence on a " + status + " cycle");
    }
}
