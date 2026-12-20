package com.openlab.qualitos.quality.standards.suggestion.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Les invariants de l'analyse en arrière-plan, en JUnit nu. */
class EvidenceAnalysisTest {

    static final Instant T0 = Instant.parse("2026-12-20T09:00:00Z");
    static final UUID TENANT = UUID.randomUUID();

    static EvidenceAnalysis running() {
        return EvidenceAnalysis.start(UUID.randomUUID(), TENANT, UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), T0);
    }

    @Test
    void une_analyse_nait_en_cours_sans_resultat() {
        EvidenceAnalysis a = running();
        assertThat(a.getStatus()).isEqualTo(AnalysisStatus.RUNNING);
        assertThat(a.isRunning()).isTrue();
        assertThat(a.getOutcome()).isNull();
        assertThat(a.getFailure()).isNull();
        assertThat(a.getFinishedAt()).isNull();
        assertThat(a.getStartedAt()).isEqualTo(T0);
        assertThat(a.getTenantId()).isEqualTo(TENANT);
        assertThat(a.getProposed()).isZero();
        assertThat(a.getTooWeak()).isZero();
    }

    @Test
    void une_analyse_aboutie_porte_son_resultat_et_ne_se_termine_qu_une_fois() {
        EvidenceAnalysis a = running();
        a.complete(AnalysisOutcome.PROPOSED, 2, 1, T0.plusSeconds(182));

        assertThat(a.getStatus()).isEqualTo(AnalysisStatus.DONE);
        assertThat(a.isRunning()).isFalse();
        assertThat(a.getOutcome()).isEqualTo(AnalysisOutcome.PROPOSED);
        assertThat(a.getProposed()).isEqualTo(2);
        assertThat(a.getTooWeak()).isEqualTo(1);
        assertThat(a.getFinishedAt()).isEqualTo(T0.plusSeconds(182));
        Instant later = T0.plusSeconds(200);
        assertThatThrownBy(() -> a.complete(AnalysisOutcome.NO_CANDIDATE, 0, 0, later))
                .isInstanceOf(SuggestionStateException.class);
        assertThatThrownBy(() -> a.fail(AnalysisFailure.ERROR, later))
                .isInstanceOf(SuggestionStateException.class);
    }

    @Test
    void une_analyse_en_echec_dit_pourquoi() {
        EvidenceAnalysis a = running();
        a.fail(AnalysisFailure.SATURATED, T0);
        assertThat(a.getStatus()).isEqualTo(AnalysisStatus.FAILED);
        assertThat(a.getFailure()).isEqualTo(AnalysisFailure.SATURATED);
        assertThat(a.getOutcome()).isNull();
    }

    @Test
    void une_cloture_incomplete_est_refusee() {
        EvidenceAnalysis a = running();
        assertThatThrownBy(() -> a.complete(null, 0, 0, T0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> a.complete(AnalysisOutcome.PROPOSED, -1, 0, T0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> a.complete(AnalysisOutcome.PROPOSED, 0, -1, T0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> a.complete(AnalysisOutcome.PROPOSED, 0, 0, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> a.fail(null, T0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> a.fail(AnalysisFailure.ERROR, null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(a.isRunning()).isTrue();
    }

    @Test
    void passee_son_echeance_une_analyse_en_cours_expire() {
        EvidenceAnalysis a = running();
        Instant edge = T0.plus(EvidenceAnalysis.DEADLINE);
        assertThat(a.expiredAt(edge)).isFalse();
        assertThat(a.expireIfOverdue(edge)).isFalse();
        assertThat(a.isRunning()).isTrue();

        Instant after = edge.plusSeconds(1);
        assertThat(a.expiredAt(after)).isTrue();
        assertThat(a.expireIfOverdue(after)).isTrue();
        assertThat(a.getFailure()).isEqualTo(AnalysisFailure.EXPIRED);
        assertThat(a.getFinishedAt()).isEqualTo(after);
        // Terminée, elle n'expire plus.
        assertThat(a.expiredAt(after.plusSeconds(60))).isFalse();
        assertThat(a.expireIfOverdue(after.plusSeconds(60))).isFalse();
    }

    @Test
    void la_reconstitution_garde_la_coherence_de_l_etat() {
        UUID id = UUID.randomUUID();
        UUID adoption = UUID.randomUUID();
        UUID evidence = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        EvidenceAnalysis done = EvidenceAnalysis.rehydrate(id, TENANT, adoption, evidence, actor, T0,
                AnalysisStatus.DONE, AnalysisOutcome.NOTHING_TO_PROPOSE, 0, 2, null, T0.plusSeconds(51));
        assertThat(done.getId()).isEqualTo(id);
        assertThat(done.getAdoptionId()).isEqualTo(adoption);
        assertThat(done.getEvidenceId()).isEqualTo(evidence);
        assertThat(done.getRequestedBy()).isEqualTo(actor);
        assertThat(done.getTooWeak()).isEqualTo(2);

        assertThatThrownBy(() -> EvidenceAnalysis.rehydrate(id, TENANT, adoption, evidence, actor, T0,
                AnalysisStatus.RUNNING, null, 0, 0, null, T0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceAnalysis.rehydrate(id, TENANT, adoption, evidence, actor, T0,
                AnalysisStatus.DONE, null, 0, 0, null, T0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceAnalysis.rehydrate(id, TENANT, adoption, evidence, actor, T0,
                AnalysisStatus.FAILED, null, 0, 0, null, T0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceAnalysis.rehydrate(id, TENANT, adoption, evidence, actor, T0,
                AnalysisStatus.DONE, AnalysisOutcome.PROPOSED, -1, 0, null, T0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceAnalysis.rehydrate(id, TENANT, adoption, evidence, actor, T0,
                AnalysisStatus.DONE, AnalysisOutcome.PROPOSED, 0, -1, null, T0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void une_analyse_incomplete_n_existe_pas() {
        UUID x = UUID.randomUUID();
        assertThatThrownBy(() -> EvidenceAnalysis.start(null, x, x, x, x, T0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceAnalysis.start(x, null, x, x, x, T0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceAnalysis.start(x, x, null, x, x, T0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceAnalysis.start(x, x, x, null, x, T0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceAnalysis.start(x, x, x, x, null, T0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceAnalysis.start(x, x, x, x, x, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EvidenceAnalysis.rehydrate(x, x, x, x, x, T0, null, null, 0, 0, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
