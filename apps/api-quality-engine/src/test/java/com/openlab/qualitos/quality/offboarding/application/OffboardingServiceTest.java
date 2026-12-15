package com.openlab.qualitos.quality.offboarding.application;

import com.openlab.qualitos.crypto.application.HybridSignatureService;
import com.openlab.qualitos.crypto.domain.model.SignatureAlgorithm;
import com.openlab.qualitos.crypto.domain.model.SignatureEnvelope;
import com.openlab.qualitos.quality.offboarding.domain.ExportReceipt;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingJob;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingJobRepository;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingStateException;
import com.openlab.qualitos.quality.offboarding.domain.PurgeReport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OffboardingServiceTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-15T09:00:00Z");
    private static final String SHA = "c".repeat(64);

    private OffboardingJobRepository jobs;
    private OffboardingPorts.Staging staging;
    private OffboardingPorts.TenantArchive archive;
    private OffboardingPorts.TenantDataEraser dataEraser;
    private OffboardingPorts.TenantFilesEraser filesEraser;
    private OffboardingPorts.RagCollectionEraser ragEraser;
    private OffboardingPorts.ArchiveLink link;
    private OffboardingPorts.CertificateAnchor anchor;
    private HybridSignatureService signer;
    private OffboardingService service;

    @BeforeEach
    void setUp() {
        jobs = mock(OffboardingJobRepository.class);
        staging = mock(OffboardingPorts.Staging.class);
        archive = mock(OffboardingPorts.TenantArchive.class);
        dataEraser = mock(OffboardingPorts.TenantDataEraser.class);
        filesEraser = mock(OffboardingPorts.TenantFilesEraser.class);
        ragEraser = mock(OffboardingPorts.RagCollectionEraser.class);
        link = mock(OffboardingPorts.ArchiveLink.class);
        anchor = mock(OffboardingPorts.CertificateAnchor.class);
        signer = mock(HybridSignatureService.class);
        OffboardingPorts.ActorProvider actors = () -> "super-admin";
        when(jobs.save(any())).thenAnswer(i -> i.getArgument(0));
        when(jobs.findLatest(any(), any())).thenReturn(Optional.empty());
        service = new OffboardingService(jobs, staging, archive, dataEraser, filesEraser, ragEraser, link, anchor,
                actors, signer, Runnable::run, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static ExportReceipt receipt() {
        return new ExportReceipt("offboarding/" + TENANT + "/export.zip", "a".repeat(64), 10, 3, "b".repeat(64),
                Map.of("capa", 1L));
    }

    private static OffboardingJob job(OffboardingJob.Kind kind, OffboardingJob.Status status, PurgeReport purge) {
        return OffboardingJob.restore(UUID.randomUUID(), TENANT, kind, "sa", NOW.minusSeconds(60), status,
                status == OffboardingJob.Status.RUNNING ? null : NOW, null,
                kind == OffboardingJob.Kind.EXPORT && status == OffboardingJob.Status.DONE ? receipt() : null, purge);
    }

    private void latest(OffboardingJob.Kind kind, OffboardingJob job) {
        when(jobs.findLatest(TENANT, kind)).thenReturn(Optional.of(job));
    }

    private static PurgeReport fullReport() {
        return PurgeReport.empty().withDatabase(Map.of("capa", 1L), new PurgeReport.AuditTrailErasure(1, 1, 1))
                .withFiles(1, 1).withRag("c");
    }

    // ------------------------------------------------------------ export

    @Test
    void export_builds_the_archive_in_the_background_and_discards_the_staged_part() {
        Path staged = Path.of("part.zip");
        InputStream body = new ByteArrayInputStream(new byte[] {1});
        when(staging.stage(body)).thenReturn(staged);
        when(archive.build(eq(TENANT), eq(staged), any())).thenReturn(receipt());

        OffboardingJob job = service.startExport(TENANT, body);

        assertThat(job.done()).isTrue();
        assertThat(job.actor()).isEqualTo("super-admin");
        assertThat(job.export()).isEqualTo(receipt());
        verify(staging).discard(staged);
    }

    @Test
    void a_failed_export_is_recorded_with_its_cause_and_the_part_is_still_discarded() {
        Path staged = Path.of("part.zip");
        when(staging.stage(any())).thenReturn(staged);
        when(archive.build(any(), any(), any())).thenThrow(new IllegalStateException("stockage injoignable"));

        OffboardingJob job = service.startExport(TENANT, InputStream.nullInputStream());

        assertThat(job.status()).isEqualTo(OffboardingJob.Status.FAILED);
        assertThat(job.failureReason()).isEqualTo("stockage injoignable");
        verify(staging).discard(staged);
    }

    @Test
    void no_export_once_any_erasure_has_been_engaged() {
        latest(OffboardingJob.Kind.PURGE, job(OffboardingJob.Kind.PURGE, OffboardingJob.Status.FAILED, null));

        assertThatThrownBy(() -> service.startExport(TENANT, InputStream.nullInputStream()))
                .isInstanceOf(OffboardingStateException.class);
        verify(staging, never()).stage(any());
    }

    @Test
    void no_second_export_while_one_is_running() {
        latest(OffboardingJob.Kind.EXPORT, job(OffboardingJob.Kind.EXPORT, OffboardingJob.Status.RUNNING, null));

        assertThatThrownBy(() -> service.startExport(TENANT, InputStream.nullInputStream()))
                .isInstanceOf(OffboardingStateException.class);
    }

    @Test
    void a_missing_tenant_is_refused() {
        assertThatThrownBy(() -> service.startExport(null, InputStream.nullInputStream()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.latest(null, OffboardingJob.Kind.EXPORT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void latest_reads_the_repository() {
        OffboardingJob export = job(OffboardingJob.Kind.EXPORT, OffboardingJob.Status.DONE, null);
        latest(OffboardingJob.Kind.EXPORT, export);

        assertThat(service.latest(TENANT, OffboardingJob.Kind.EXPORT)).contains(export);
    }

    @Test
    void the_download_link_needs_a_finished_export() {
        assertThatThrownBy(() -> service.exportLink(TENANT)).isInstanceOf(OffboardingStateException.class);
    }

    @Test
    void the_download_link_is_refused_once_the_archive_is_erased() {
        latest(OffboardingJob.Kind.EXPORT, job(OffboardingJob.Kind.EXPORT, OffboardingJob.Status.DONE, null));
        latest(OffboardingJob.Kind.PURGE, job(OffboardingJob.Kind.PURGE, OffboardingJob.Status.FAILED,
                PurgeReport.empty().withFiles(1, 1)));

        assertThatThrownBy(() -> service.exportLink(TENANT)).isInstanceOf(OffboardingStateException.class);
    }

    @Test
    void the_download_link_is_short_lived() throws Exception {
        latest(OffboardingJob.Kind.EXPORT, job(OffboardingJob.Kind.EXPORT, OffboardingJob.Status.DONE, null));
        latest(OffboardingJob.Kind.PURGE, job(OffboardingJob.Kind.PURGE, OffboardingJob.Status.FAILED,
                PurgeReport.empty()));
        when(link.link(receipt().archiveKey(), OffboardingService.LINK_TTL, "qualitos-export-" + TENANT + ".zip"))
                .thenReturn(URI.create("https://minio.example/x").toURL());

        OffboardingService.ArchiveLinkView view = service.exportLink(TENANT);

        assertThat(view.url()).isEqualTo("https://minio.example/x");
        assertThat(view.expiresAt()).isEqualTo(NOW.plus(OffboardingService.LINK_TTL));
    }

    // ------------------------------------------------------------ effacement

    @Test
    void no_erasure_without_a_finished_export() {
        assertThatThrownBy(() -> service.startPurge(TENANT)).isInstanceOf(OffboardingStateException.class);
        latest(OffboardingJob.Kind.EXPORT, job(OffboardingJob.Kind.EXPORT, OffboardingJob.Status.FAILED, null));
        assertThatThrownBy(() -> service.startPurge(TENANT)).isInstanceOf(OffboardingStateException.class);
    }

    @Test
    void no_second_erasure_while_one_is_running() {
        latest(OffboardingJob.Kind.EXPORT, job(OffboardingJob.Kind.EXPORT, OffboardingJob.Status.DONE, null));
        latest(OffboardingJob.Kind.PURGE, job(OffboardingJob.Kind.PURGE, OffboardingJob.Status.RUNNING,
                PurgeReport.empty()));

        assertThatThrownBy(() -> service.startPurge(TENANT)).isInstanceOf(OffboardingStateException.class);
    }

    @Test
    void a_finished_erasure_is_returned_as_is() {
        latest(OffboardingJob.Kind.EXPORT, job(OffboardingJob.Kind.EXPORT, OffboardingJob.Status.DONE, null));
        OffboardingJob done = job(OffboardingJob.Kind.PURGE, OffboardingJob.Status.DONE, fullReport());
        latest(OffboardingJob.Kind.PURGE, done);

        assertThat(service.startPurge(TENANT)).isSameAs(done);
        verify(dataEraser, never()).erase(any(), any());
    }

    @Test
    void an_erasure_runs_every_step_and_completes() {
        latest(OffboardingJob.Kind.EXPORT, job(OffboardingJob.Kind.EXPORT, OffboardingJob.Status.DONE, null));
        when(dataEraser.erase(TENANT, "super-admin")).thenReturn(new OffboardingPorts.DataErasure(
                Map.of("capa", 2L), new PurgeReport.AuditTrailErasure(5, 1, 2)));
        when(filesEraser.erase(TENANT)).thenReturn(new OffboardingPorts.FilesErasure(7, 1));
        when(ragEraser.forget(TENANT)).thenReturn("tenant_coll");
        when(filesEraser.nothingLeft(TENANT)).thenReturn(true);

        OffboardingJob job = service.startPurge(TENANT);

        assertThat(job.done()).isTrue();
        assertThat(job.purge().deletedRows()).containsEntry("capa", 2L);
        assertThat(job.purge().auditTrail().events()).isEqualTo(5);
        assertThat(job.purge().filesDeleted()).isEqualTo(7);
        assertThat(job.purge().archivesDeleted()).isEqualTo(1);
        assertThat(job.purge().ragCollection()).isEqualTo("tenant_coll");
    }

    @Test
    void a_resumed_erasure_skips_finished_steps_and_adds_file_counts() {
        latest(OffboardingJob.Kind.EXPORT, job(OffboardingJob.Kind.EXPORT, OffboardingJob.Status.DONE, null));
        PurgeReport previous = PurgeReport.empty()
                .withDatabase(Map.of("capa", 2L), new PurgeReport.AuditTrailErasure(5, 1, 2)).withFiles(3, 1);
        latest(OffboardingJob.Kind.PURGE, job(OffboardingJob.Kind.PURGE, OffboardingJob.Status.FAILED, previous));
        when(filesEraser.erase(TENANT)).thenReturn(new OffboardingPorts.FilesErasure(2, 0));
        when(ragEraser.forget(TENANT)).thenReturn("tenant_coll");
        when(filesEraser.nothingLeft(TENANT)).thenReturn(true);

        OffboardingJob job = service.startPurge(TENANT);

        assertThat(job.done()).isTrue();
        assertThat(job.purge().deletedRows()).containsEntry("capa", 2L);
        assertThat(job.purge().filesDeleted()).isEqualTo(5);
        assertThat(job.purge().archivesDeleted()).isEqualTo(1);
        verify(dataEraser, never()).erase(any(), any());
    }

    @Test
    void a_failing_step_keeps_the_progress_already_made() {
        latest(OffboardingJob.Kind.EXPORT, job(OffboardingJob.Kind.EXPORT, OffboardingJob.Status.DONE, null));
        when(dataEraser.erase(TENANT, "super-admin")).thenReturn(new OffboardingPorts.DataErasure(
                Map.of("capa", 2L), new PurgeReport.AuditTrailErasure(5, 1, 2)));
        when(filesEraser.erase(TENANT)).thenThrow(new IllegalStateException("objets résistants"));

        OffboardingJob job = service.startPurge(TENANT);

        assertThat(job.status()).isEqualTo(OffboardingJob.Status.FAILED);
        assertThat(job.failureReason()).isEqualTo("objets résistants");
        assertThat(job.purge().databaseDone()).isTrue();
        assertThat(job.purge().filesDone()).isFalse();
    }

    @Test
    void an_erasure_fails_when_objects_remain_after_it() {
        latest(OffboardingJob.Kind.EXPORT, job(OffboardingJob.Kind.EXPORT, OffboardingJob.Status.DONE, null));
        when(dataEraser.erase(any(), any())).thenReturn(new OffboardingPorts.DataErasure(
                Map.of(), new PurgeReport.AuditTrailErasure(0, 0, 0)));
        when(filesEraser.erase(TENANT)).thenReturn(new OffboardingPorts.FilesErasure(0, 0));
        when(ragEraser.forget(TENANT)).thenReturn("tenant_coll");
        when(filesEraser.nothingLeft(TENANT)).thenReturn(false);

        OffboardingJob job = service.startPurge(TENANT);

        assertThat(job.status()).isEqualTo(OffboardingJob.Status.FAILED);
        assertThat(job.purge().ragDone()).isTrue();
    }

    // ------------------------------------------------------------ certificat

    @Test
    void the_seal_needs_a_lowercase_sha256() {
        assertThatThrownBy(() -> service.sealCertificate(TENANT, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.sealCertificate(TENANT, "ABC")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.sealCertificate(TENANT, "C".repeat(64)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.sealCertificate(null, SHA)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void no_seal_before_the_erasure_is_finished() {
        latest(OffboardingJob.Kind.PURGE, job(OffboardingJob.Kind.PURGE, OffboardingJob.Status.FAILED,
                PurgeReport.empty()));

        assertThatThrownBy(() -> service.sealCertificate(TENANT, SHA)).isInstanceOf(OffboardingStateException.class);
        verify(signer, never()).sign(any(), any());
    }

    @Test
    void no_seal_while_objects_of_the_tenant_remain() {
        latest(OffboardingJob.Kind.PURGE, job(OffboardingJob.Kind.PURGE, OffboardingJob.Status.DONE, fullReport()));
        when(filesEraser.nothingLeft(TENANT)).thenReturn(false);

        assertThatThrownBy(() -> service.sealCertificate(TENANT, SHA)).isInstanceOf(OffboardingStateException.class);
        verify(signer, never()).sign(any(), any());
    }

    @Test
    void the_seal_signs_the_hash_in_the_certificate_context_and_anchors_it() {
        latest(OffboardingJob.Kind.PURGE, job(OffboardingJob.Kind.PURGE, OffboardingJob.Status.DONE, fullReport()));
        when(filesEraser.nothingLeft(TENANT)).thenReturn(true);
        SignatureEnvelope envelope = new SignatureEnvelope(SignatureEnvelope.CURRENT_VERSION, "hybrid", "k1", NOW,
                List.of(new SignatureEnvelope.Part(SignatureAlgorithm.ED25519, new byte[] {1}, new byte[] {2})));
        when(signer.sign(OffboardingService.CERTIFICATE_CONTEXT, SHA.getBytes(StandardCharsets.UTF_8)))
                .thenReturn(envelope);
        when(anchor.anchor(SHA)).thenReturn("receipt-1");

        OffboardingService.CertificateSeal seal = service.sealCertificate(TENANT, SHA);

        assertThat(seal.signatureEnvelope()).isEqualTo(envelope.encode());
        assertThat(seal.anchorRef()).isEqualTo("receipt-1");
        assertThat(seal.sealedAt()).isEqualTo(NOW);
    }

    // ------------------------------------------------------------ reprise

    @Test
    void running_jobs_are_failed_at_startup() {
        OffboardingJob a = job(OffboardingJob.Kind.EXPORT, OffboardingJob.Status.RUNNING, null);
        OffboardingJob b = job(OffboardingJob.Kind.PURGE, OffboardingJob.Status.RUNNING, PurgeReport.empty());
        when(jobs.findRunning()).thenReturn(List.of(a, b));

        assertThat(service.failInterrupted()).isEqualTo(2);
        assertThat(a.status()).isEqualTo(OffboardingJob.Status.FAILED);
        assertThat(b.failureReason()).contains("redémarrage");
        verify(jobs).save(a);
        verify(jobs).save(b);
    }
}
