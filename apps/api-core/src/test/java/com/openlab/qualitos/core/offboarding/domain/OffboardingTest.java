package com.openlab.qualitos.core.offboarding.domain;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OffboardingTest {

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");
    private static final UUID ACTOR = UUID.randomUUID();

    private static Clock at(Instant instant) {
        return Clock.fixed(instant, ZoneOffset.UTC);
    }

    private static ArchiveFacts facts() {
        return new ArchiveFacts("a".repeat(64), 10, 2, "b".repeat(64));
    }

    private static StepReport report() {
        return new StepReport(Map.of("t", 3L), null, T0);
    }

    private static Offboarding exported() {
        Offboarding o = Offboarding.requestExport(UUID.randomUUID(), UUID.randomUUID(), "Acme", "acme", ACTOR,
                at(T0));
        o.exportSucceeded(facts(), T0);
        return o;
    }

    @Test
    void the_export_opens_the_file_and_its_success_starts_the_thirty_day_wait() {
        Offboarding o = Offboarding.requestExport(UUID.randomUUID(), UUID.randomUUID(), "Acme", "acme", ACTOR,
                at(T0));
        assertThat(o.status()).isEqualTo(Offboarding.Status.EXPORTING);
        assertThat(o.exportRequestedAt()).isEqualTo(T0);
        assertThat(o.exportRequestedBy()).isEqualTo(ACTOR);
        o.exportSucceeded(facts(), T0.plusSeconds(60));
        assertThat(o.status()).isEqualTo(Offboarding.Status.EXPORT_READY);
        assertThat(o.exportedAt()).isEqualTo(T0.plusSeconds(60));
        assertThat(o.purgeNotBefore()).isEqualTo(T0.plusSeconds(60).plus(Duration.ofDays(30)));
        assertThat(o.archive()).isEqualTo(facts());
        assertThat(o.tenantName()).isEqualTo("Acme");
        assertThat(o.tenantSlug()).isEqualTo("acme");
        assertThat(o.id()).isNotNull();
        assertThat(o.tenantId()).isNotNull();
    }

    @Test
    void a_failed_export_keeps_a_bounded_reason_and_can_be_restarted() {
        Offboarding o = Offboarding.requestExport(UUID.randomUUID(), UUID.randomUUID(), "Acme", null, ACTOR, at(T0));
        o.exportFailed("x".repeat(800));
        assertThat(o.status()).isEqualTo(Offboarding.Status.EXPORT_FAILED);
        assertThat(o.failureReason()).hasSize(Offboarding.MAX_REASON);
        o.restartExport(ACTOR, at(T0.plusSeconds(5)));
        assertThat(o.status()).isEqualTo(Offboarding.Status.EXPORTING);
        assertThat(o.failureReason()).isNull();
        assertThat(o.exportRequestedAt()).isEqualTo(T0.plusSeconds(5));
        o.exportFailed("  ");
        assertThat(o.failureReason()).isEqualTo("cause inconnue");
        Offboarding other = Offboarding.requestExport(UUID.randomUUID(), UUID.randomUUID(), "Acme", null, ACTOR,
                at(T0));
        other.exportFailed(null);
        assertThat(other.failureReason()).isEqualTo("cause inconnue");
    }

    @Test
    void the_export_transitions_refuse_the_wrong_state() {
        Offboarding o = exported();
        assertThatThrownBy(() -> o.restartExport(ACTOR, at(T0))).isInstanceOf(OffboardingStateException.class);
        assertThatThrownBy(() -> o.exportSucceeded(facts(), T0)).isInstanceOf(OffboardingStateException.class);
        assertThatThrownBy(() -> o.exportFailed("x")).isInstanceOf(OffboardingStateException.class);
    }

    @Test
    void the_purge_is_refused_before_thirty_days_and_accepted_on_the_dot() {
        Offboarding o = exported();
        Instant almost = T0.plus(Duration.ofDays(30)).minusSeconds(1);
        assertThatThrownBy(() -> o.startPurge("Acme", ACTOR, at(almost)))
                .isInstanceOf(PurgeTooEarlyException.class)
                .satisfies(e -> assertThat(((PurgeTooEarlyException) e).notBefore())
                        .isEqualTo(T0.plus(Duration.ofDays(30))));
        assertThat(o.status()).isEqualTo(Offboarding.Status.EXPORT_READY);
        assertThat(o.startPurge("Acme", ACTOR, at(T0.plus(Duration.ofDays(30))))).isTrue();
        assertThat(o.status()).isEqualTo(Offboarding.Status.PURGING);
        assertThat(o.purgeStartedBy()).isEqualTo(ACTOR);
        assertThat(o.purgeStartedAt()).isEqualTo(T0.plus(Duration.ofDays(30)));
        assertThat(o.startPurge(" Acme ", ACTOR, at(T0.plus(Duration.ofDays(31))))).isFalse();
    }

    @Test
    void the_purge_requires_the_exact_tenant_name_and_an_export() {
        Offboarding o = exported();
        Clock late = at(T0.plus(Duration.ofDays(40)));
        assertThatThrownBy(() -> o.startPurge(null, ACTOR, late)).isInstanceOf(TenantNameMismatchException.class);
        assertThatThrownBy(() -> o.startPurge("acme", ACTOR, late)).isInstanceOf(TenantNameMismatchException.class);
        Offboarding exporting = Offboarding.requestExport(UUID.randomUUID(), UUID.randomUUID(), "Acme", null, ACTOR,
                at(T0));
        assertThatThrownBy(() -> exporting.startPurge("Acme", ACTOR, late))
                .isInstanceOf(OffboardingStateException.class);
    }

    @Test
    void the_steps_are_recorded_once_and_the_certificate_closes_the_file() {
        Offboarding o = exported();
        assertThatThrownBy(() -> o.recordStep(Offboarding.Step.CORE, report()))
                .isInstanceOf(OffboardingStateException.class);
        o.startPurge("Acme", ACTOR, at(T0.plus(Duration.ofDays(30))));
        ErasureCertificate cert = new ErasureCertificate(new byte[] {1}, "c".repeat(64), "{}", "ref", T0);
        o.recordStep(Offboarding.Step.QUALITY_ENGINE, report());
        assertThat(o.stepDone(Offboarding.Step.QUALITY_ENGINE)).isTrue();
        assertThatThrownBy(() -> o.recordStep(Offboarding.Step.QUALITY_ENGINE, report()))
                .isInstanceOf(OffboardingStateException.class);
        assertThatThrownBy(() -> o.purged(cert, T0)).isInstanceOf(OffboardingStateException.class);
        o.recordStep(Offboarding.Step.IOT_HUB, report());
        o.recordStep(Offboarding.Step.IDENTITY, report());
        assertThat(o.allStepsDone()).isFalse();
        o.recordStep(Offboarding.Step.CORE, report());
        assertThat(o.allStepsDone()).isTrue();
        assertThat(o.steps()).hasSize(4);
        o.purged(cert, T0.plusSeconds(9));
        assertThat(o.status()).isEqualTo(Offboarding.Status.PURGED);
        assertThat(o.purgedAt()).isEqualTo(T0.plusSeconds(9));
        assertThat(o.certificate()).isSameAs(cert);
        assertThatThrownBy(() -> o.purged(cert, T0)).isInstanceOf(OffboardingStateException.class);
    }

    @Test
    void a_purge_step_failure_is_kept_bounded_and_cleared_on_resume() {
        Offboarding o = exported();
        assertThatThrownBy(() -> o.purgeStepFailed("x")).isInstanceOf(OffboardingStateException.class);
        Clock late = at(T0.plus(Duration.ofDays(30)));
        o.startPurge("Acme", ACTOR, late);
        o.purgeStepFailed("y".repeat(900));
        assertThat(o.failureReason()).hasSize(Offboarding.MAX_REASON);
        o.purgeStepFailed(null);
        assertThat(o.failureReason()).isEqualTo("cause inconnue");
        o.startPurge("Acme", ACTOR, late);
        assertThat(o.failureReason()).isNull();
        assertThat(o.status()).isEqualTo(Offboarding.Status.PURGING);
    }

    @Test
    void restore_rebuilds_every_field() {
        Map<Offboarding.Step, StepReport> steps = new LinkedHashMap<>();
        steps.put(Offboarding.Step.CORE, report());
        Offboarding o = Offboarding.restore(UUID.randomUUID(), UUID.randomUUID(), "Acme", "acme",
                Offboarding.Status.PURGING, T0, ACTOR, T0, T0, "r", facts(), T0, ACTOR, steps, null, null);
        assertThat(o.failureReason()).isEqualTo("r");
        assertThat(o.stepDone(Offboarding.Step.CORE)).isTrue();
        Offboarding empty = Offboarding.restore(UUID.randomUUID(), UUID.randomUUID(), "Acme", "acme",
                Offboarding.Status.EXPORTING, T0, ACTOR, null, null, null, null, null, null, null, null, null);
        assertThat(empty.steps()).isEmpty();
    }

    @Test
    void value_objects_protect_their_content() {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("a", 2L);
        counts.put("b", 3L);
        StepReport r = new StepReport(counts, "n", T0);
        counts.put("c", 1L);
        assertThat(r.counts()).hasSize(2);
        assertThat(r.total()).isEqualTo(5);
        assertThatThrownBy(() -> r.counts().put("x", 1L)).isInstanceOf(UnsupportedOperationException.class);

        byte[] pdf = {1, 2};
        ErasureCertificate c = new ErasureCertificate(pdf, "s", "e", null, T0);
        pdf[0] = 9;
        assertThat(c.pdf()[0]).isEqualTo((byte) 1);
        c.pdf()[1] = 9;
        assertThat(c.pdf()[1]).isEqualTo((byte) 2);
        assertThat(new TenantNameMismatchException().getMessage()).contains("nom");
    }
}
