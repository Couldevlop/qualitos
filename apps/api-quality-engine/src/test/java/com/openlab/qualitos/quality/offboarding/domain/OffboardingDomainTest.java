package com.openlab.qualitos.quality.offboarding.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OffboardingDomainTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant T1 = Instant.parse("2026-12-01T10:05:00Z");

    private static ExportReceipt receipt() {
        return new ExportReceipt("offboarding/x/export.zip", "a".repeat(64), 10, 3, "b".repeat(64),
                Map.of("capa", 2L));
    }

    private static PurgeReport complete() {
        return PurgeReport.empty().withDatabase(Map.of("capa", 1L), new PurgeReport.AuditTrailErasure(3, 1, 2))
                .withFiles(4, 1).withRag("tenant_x");
    }

    @Test
    void an_export_starts_running_and_completes_once_with_its_receipt() {
        OffboardingJob job = OffboardingJob.start(UUID.randomUUID(), TENANT, OffboardingJob.Kind.EXPORT, "sa", T0);

        assertThat(job.running()).isTrue();
        assertThat(job.done()).isFalse();
        job.completeExport(receipt(), T1);

        assertThat(job.status()).isEqualTo(OffboardingJob.Status.DONE);
        assertThat(job.done()).isTrue();
        assertThat(job.finishedAt()).isEqualTo(T1);
        assertThat(job.export().rowCounts()).containsEntry("capa", 2L);
        assertThat(job.targetTenantId()).isEqualTo(TENANT);
        assertThat(job.kind()).isEqualTo(OffboardingJob.Kind.EXPORT);
        assertThat(job.actor()).isEqualTo("sa");
        assertThat(job.startedAt()).isEqualTo(T0);
        assertThat(job.id()).isNotNull();
        assertThat(job.failureReason()).isNull();
        assertThat(job.purge()).isNull();
        assertThatThrownBy(() -> job.completeExport(receipt(), T1)).isInstanceOf(OffboardingStateException.class);
        assertThatThrownBy(() -> job.fail("x", T1)).isInstanceOf(OffboardingStateException.class);
    }

    @Test
    void a_job_of_the_wrong_kind_is_refused() {
        OffboardingJob export = OffboardingJob.start(UUID.randomUUID(), TENANT, OffboardingJob.Kind.EXPORT, "sa", T0);
        OffboardingJob purge = OffboardingJob.start(UUID.randomUUID(), TENANT, OffboardingJob.Kind.PURGE, "sa", T0);

        assertThatThrownBy(() -> export.recordPurgeProgress(PurgeReport.empty()))
                .isInstanceOf(OffboardingStateException.class);
        assertThatThrownBy(() -> export.completePurge(complete(), T1)).isInstanceOf(OffboardingStateException.class);
        assertThatThrownBy(() -> purge.completeExport(receipt(), T1)).isInstanceOf(OffboardingStateException.class);
    }

    @Test
    void a_purge_records_progress_and_completes_only_when_every_step_is_done() {
        OffboardingJob job = OffboardingJob.start(UUID.randomUUID(), TENANT, OffboardingJob.Kind.PURGE, "sa", T0);
        PurgeReport partial = PurgeReport.empty().withDatabase(Map.of("capa", 1L),
                new PurgeReport.AuditTrailErasure(1, 1, 0));

        job.recordPurgeProgress(partial);
        assertThat(job.purge()).isEqualTo(partial);
        assertThatThrownBy(() -> job.completePurge(partial, T1)).isInstanceOf(OffboardingStateException.class);
        assertThatThrownBy(() -> job.completePurge(null, T1)).isInstanceOf(NullPointerException.class);

        job.completePurge(complete(), T1);
        assertThat(job.done()).isTrue();
        assertThatThrownBy(() -> job.recordPurgeProgress(partial)).isInstanceOf(OffboardingStateException.class);
    }

    @Test
    void a_failure_keeps_a_bounded_reason_and_a_blank_one_is_named() {
        OffboardingJob longer = OffboardingJob.start(UUID.randomUUID(), TENANT, OffboardingJob.Kind.EXPORT, "sa", T0);
        longer.fail("x".repeat(OffboardingJob.MAX_REASON + 50), T1);
        assertThat(longer.status()).isEqualTo(OffboardingJob.Status.FAILED);
        assertThat(longer.failureReason()).hasSize(OffboardingJob.MAX_REASON);

        OffboardingJob blank = OffboardingJob.start(UUID.randomUUID(), TENANT, OffboardingJob.Kind.EXPORT, "sa", T0);
        blank.fail("  ", T1);
        assertThat(blank.failureReason()).isEqualTo("cause inconnue");

        OffboardingJob none = OffboardingJob.start(UUID.randomUUID(), TENANT, OffboardingJob.Kind.EXPORT, "sa", T0);
        none.fail(null, T1);
        assertThat(none.failureReason()).isEqualTo("cause inconnue");
        assertThatThrownBy(() -> OffboardingJob.start(UUID.randomUUID(), TENANT, OffboardingJob.Kind.EXPORT, "sa", T0)
                .fail("x", null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void restore_keeps_every_field() {
        UUID id = UUID.randomUUID();
        OffboardingJob job = OffboardingJob.restore(id, TENANT, OffboardingJob.Kind.PURGE, "sa", T0,
                OffboardingJob.Status.FAILED, T1, "boom", null, complete());

        assertThat(job.id()).isEqualTo(id);
        assertThat(job.status()).isEqualTo(OffboardingJob.Status.FAILED);
        assertThat(job.failureReason()).isEqualTo("boom");
        assertThat(job.purge().complete()).isTrue();
        assertThatThrownBy(() -> OffboardingJob.restore(null, TENANT, OffboardingJob.Kind.PURGE, "sa", T0,
                OffboardingJob.Status.FAILED, T1, null, null, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void purge_report_tracks_each_step() {
        PurgeReport empty = PurgeReport.empty();
        assertThat(empty.databaseDone()).isFalse();
        assertThat(empty.filesDone()).isFalse();
        assertThat(empty.ragDone()).isFalse();
        assertThat(empty.complete()).isFalse();
        assertThat(empty.deletedRows()).isNull();

        PurgeReport db = empty.withDatabase(Map.of("a", 1L), null);
        assertThat(db.databaseDone()).isFalse();
        PurgeReport files = empty.withFiles(1, 0);
        assertThat(files.filesDone()).isTrue();
        assertThat(files.databaseDone()).isFalse();
        PurgeReport rag = empty.withRag("c");
        assertThat(rag.ragDone()).isTrue();
        assertThat(complete().complete()).isTrue();
        assertThat(complete().auditTrail().anchorReceipts()).isEqualTo(2);
    }

    @Test
    void reports_copy_their_maps() {
        Map<String, Long> rows = new HashMap<>(Map.of("b", 1L, "a", 2L));
        ExportReceipt r = new ExportReceipt("k", "s", 1, 1, "m", rows);
        PurgeReport p = PurgeReport.empty().withDatabase(rows, new PurgeReport.AuditTrailErasure(0, 0, 0));
        rows.put("c", 3L);

        assertThat(r.rowCounts()).containsOnlyKeys("a", "b");
        assertThat(r.rowCounts().keySet()).containsExactly("a", "b");
        assertThat(p.deletedRows()).doesNotContainKey("c");
        assertThatThrownBy(() -> r.rowCounts().put("d", 1L)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> new ExportReceipt(null, "s", 1, 1, "m", Map.of()))
                .isInstanceOf(NullPointerException.class);
    }
}
