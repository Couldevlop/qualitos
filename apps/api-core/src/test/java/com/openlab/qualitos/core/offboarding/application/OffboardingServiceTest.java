package com.openlab.qualitos.core.offboarding.application;

import com.openlab.qualitos.core.offboarding.domain.ArchiveFacts;
import com.openlab.qualitos.core.offboarding.domain.Offboarding;
import com.openlab.qualitos.core.offboarding.domain.OffboardingRepository;
import com.openlab.qualitos.core.offboarding.domain.OffboardingStateException;
import com.openlab.qualitos.core.offboarding.domain.PurgeTooEarlyException;
import com.openlab.qualitos.core.offboarding.domain.TenantNameMismatchException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OffboardingServiceTest {

    private static final Instant T0 = Instant.parse("2026-11-01T08:00:00Z");
    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID ACTOR = UUID.randomUUID();
    private static final ArchiveFacts FACTS = new ArchiveFacts("a".repeat(64), 100, 3, "b".repeat(64));

    /** Persistance en mémoire : le service relit ce qu'il a enregistré. */
    static final class MemoryRepository implements OffboardingRepository {
        final Map<UUID, Offboarding> byTenant = new HashMap<>();
        int saves;

        @Override
        public Offboarding save(Offboarding o) {
            saves++;
            byTenant.put(o.tenantId(), o);
            return o;
        }

        @Override
        public Optional<Offboarding> findByTenant(UUID tenantId) {
            return Optional.ofNullable(byTenant.get(tenantId));
        }
    }

    private MemoryRepository repository;
    private OffboardingPorts.Tenants tenants;
    private OffboardingPorts.SatellitePart satellite;
    private OffboardingPorts.QualityEngine engine;
    private OffboardingPorts.IotHub iot;
    private OffboardingPorts.Accounts accounts;
    private OffboardingPorts.CoreData coreData;
    private OffboardingPorts.SecondFactor secondFactor;
    private OffboardingPorts.PlatformJournal journal;
    private OffboardingPorts.CertificateRenderer renderer;
    private final OffboardingPorts.PartWriter writer = out -> { };

    private OffboardingService service(Instant now) {
        return new OffboardingService(repository, tenants, satellite, engine, iot, accounts, coreData, secondFactor,
                () -> ACTOR, journal, renderer, Clock.fixed(now, ZoneOffset.UTC));
    }

    @BeforeEach
    void setUp() {
        repository = new MemoryRepository();
        tenants = mock(OffboardingPorts.Tenants.class);
        satellite = mock(OffboardingPorts.SatellitePart.class);
        engine = mock(OffboardingPorts.QualityEngine.class);
        iot = mock(OffboardingPorts.IotHub.class);
        accounts = mock(OffboardingPorts.Accounts.class);
        coreData = mock(OffboardingPorts.CoreData.class);
        secondFactor = mock(OffboardingPorts.SecondFactor.class);
        journal = mock(OffboardingPorts.PlatformJournal.class);
        renderer = mock(OffboardingPorts.CertificateRenderer.class);
        when(secondFactor.presented()).thenReturn(true);
        when(tenants.find(TENANT)).thenReturn(Optional.of(new OffboardingPorts.TenantFacts(TENANT, "Acme", "acme",
                true)));
        when(satellite.writerFor(TENANT)).thenReturn(writer);
        when(accounts.freeze(TENANT)).thenReturn(2);
        when(renderer.render(any())).thenReturn(new byte[] {'%', 'P', 'D', 'F'});
        when(engine.seal(eq(TENANT), anyString())).thenReturn(new OffboardingPorts.Seal("{\"env\":1}", "anchor-1"));
        when(iot.purge(TENANT)).thenReturn(Map.of("iot_devices", 4L));
        when(accounts.erase(TENANT)).thenReturn(new OffboardingPorts.AccountsErasure(2, 1));
        when(coreData.purge(TENANT)).thenReturn(Map.of("app_users", 3L));
    }

    private Offboarding exportedAndReady() {
        service(T0).startExport(TENANT);
        when(engine.exportJob(TENANT)).thenReturn(Optional.of(
                new OffboardingPorts.ExportJob(OffboardingPorts.JobStatus.DONE, T0, null, FACTS)));
        return service(T0).sync(TENANT);
    }

    private static OffboardingPorts.PurgeJob purgeJob(OffboardingPorts.JobStatus status) {
        return new OffboardingPorts.PurgeJob(status, T0, null, Map.of("capa", 7L), "qualitos_tenant_x");
    }

    // ------------------------------------------------------------ export

    @Test
    void the_export_freezes_the_tenant_then_hands_the_satellite_part_to_the_engine() {
        Offboarding o = service(T0).startExport(TENANT);
        assertThat(o.status()).isEqualTo(Offboarding.Status.EXPORTING);
        verify(tenants).deactivate(TENANT);
        verify(accounts).freeze(TENANT);
        verify(engine).startExport(TENANT, writer);
        verify(journal).record(eq(OffboardingPorts.OffboardingEvent.EXPORT_REQUESTED), eq(TENANT), anyString(),
                isNull());
        assertThat(service(T0).find(TENANT)).containsSame(o);
    }

    @Test
    void an_inactive_tenant_is_not_deactivated_twice() {
        when(tenants.find(TENANT)).thenReturn(Optional.of(new OffboardingPorts.TenantFacts(TENANT, "Acme", "acme",
                false)));
        service(T0).startExport(TENANT);
        verify(tenants, never()).deactivate(any());
    }

    @Test
    void the_export_requires_a_second_factor_and_touches_nothing_without_it() {
        when(secondFactor.presented()).thenReturn(false);
        assertThatThrownBy(() -> service(T0).startExport(TENANT)).isInstanceOf(SecondFactorRequiredException.class);
        verifyNoInteractions(tenants, accounts, engine, journal);
    }

    @Test
    void the_export_of_an_unknown_tenant_or_of_an_engaged_offboarding_is_refused() {
        UUID unknown = UUID.randomUUID();
        when(tenants.find(unknown)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service(T0).startExport(unknown)).isInstanceOf(OffboardingNotFoundException.class);
        service(T0).startExport(TENANT);
        assertThatThrownBy(() -> service(T0).startExport(TENANT)).isInstanceOf(OffboardingStateException.class);
        verify(engine, times(1)).startExport(any(), any());
    }

    @Test
    void sync_records_a_failed_export_which_can_then_be_restarted() {
        service(T0).startExport(TENANT);
        when(engine.exportJob(TENANT)).thenReturn(Optional.of(
                new OffboardingPorts.ExportJob(OffboardingPorts.JobStatus.FAILED, T0, "disque plein", null)));
        Offboarding failed = service(T0).sync(TENANT);
        assertThat(failed.status()).isEqualTo(Offboarding.Status.EXPORT_FAILED);
        assertThat(failed.failureReason()).isEqualTo("disque plein");
        Offboarding again = service(T0).startExport(TENANT);
        assertThat(again.status()).isEqualTo(Offboarding.Status.EXPORTING);
        assertThat(again.id()).isEqualTo(failed.id());
    }

    @Test
    void sync_leaves_a_running_or_unknown_export_as_it_is() {
        service(T0).startExport(TENANT);
        when(engine.exportJob(TENANT)).thenReturn(Optional.empty());
        assertThat(service(T0).sync(TENANT).status()).isEqualTo(Offboarding.Status.EXPORTING);
        when(engine.exportJob(TENANT)).thenReturn(Optional.of(
                new OffboardingPorts.ExportJob(OffboardingPorts.JobStatus.RUNNING, null, null, null)));
        assertThat(service(T0).sync(TENANT).status()).isEqualTo(Offboarding.Status.EXPORTING);
    }

    @Test
    void sync_records_the_archive_and_journals_it() {
        Offboarding o = exportedAndReady();
        assertThat(o.status()).isEqualTo(Offboarding.Status.EXPORT_READY);
        assertThat(o.archive()).isEqualTo(FACTS);
        assertThat(o.purgeNotBefore()).isEqualTo(T0.plus(Duration.ofDays(30)));
        verify(journal).record(eq(OffboardingPorts.OffboardingEvent.EXPORTED), eq(TENANT), anyString(),
                eq("{\"archiveSha256\":\"" + FACTS.sha256() + "\",\"manifestSha256\":\"" + FACTS.manifestSha256()
                        + "\"}"));
    }

    @Test
    void sync_without_offboarding_is_not_found() {
        assertThatThrownBy(() -> service(T0).sync(TENANT)).isInstanceOf(OffboardingNotFoundException.class);
    }

    @Test
    void the_download_link_needs_a_second_factor_and_a_ready_archive() {
        service(T0).startExport(TENANT);
        assertThatThrownBy(() -> service(T0).exportLink(TENANT)).isInstanceOf(OffboardingStateException.class);
        when(engine.exportJob(TENANT)).thenReturn(Optional.of(
                new OffboardingPorts.ExportJob(OffboardingPorts.JobStatus.DONE, T0, null, FACTS)));
        service(T0).sync(TENANT);
        OffboardingPorts.DownloadLink link = new OffboardingPorts.DownloadLink("https://x", T0);
        when(engine.exportLink(TENANT)).thenReturn(link);
        assertThat(service(T0).exportLink(TENANT)).isSameAs(link);
        when(secondFactor.presented()).thenReturn(false);
        assertThatThrownBy(() -> service(T0).exportLink(TENANT)).isInstanceOf(SecondFactorRequiredException.class);
    }

    // ------------------------------------------------------------ effacement

    @Test
    void the_purge_requires_a_second_factor() {
        exportedAndReady();
        when(secondFactor.presented()).thenReturn(false);
        assertThatThrownBy(() -> service(T0.plus(Duration.ofDays(31))).startPurge(TENANT, "Acme"))
                .isInstanceOf(SecondFactorRequiredException.class);
        verifyNoInteractions(iot, coreData);
    }

    @Test
    void the_purge_is_refused_before_thirty_days_or_with_a_wrong_name() {
        exportedAndReady();
        assertThatThrownBy(() -> service(T0.plus(Duration.ofDays(29))).startPurge(TENANT, "Acme"))
                .isInstanceOf(PurgeTooEarlyException.class);
        assertThatThrownBy(() -> service(T0.plus(Duration.ofDays(31))).startPurge(TENANT, "Autre"))
                .isInstanceOf(TenantNameMismatchException.class);
        verify(engine, never()).startPurge(any());
        verifyNoInteractions(iot, coreData);
        verify(accounts, never()).erase(any());
    }

    @Test
    void a_full_purge_runs_the_four_steps_and_issues_the_certificate() {
        exportedAndReady();
        when(engine.startPurge(TENANT)).thenReturn(purgeJob(OffboardingPorts.JobStatus.DONE));
        Instant now = T0.plus(Duration.ofDays(30));
        Offboarding o = service(now).startPurge(TENANT, "Acme");

        assertThat(o.status()).isEqualTo(Offboarding.Status.PURGED);
        assertThat(o.steps()).containsOnlyKeys(Offboarding.Step.values());
        assertThat(o.steps().get(Offboarding.Step.IDENTITY).counts())
                .containsEntry("comptes supprimes", 2L).containsEntry("comptes deja absents", 1L);
        assertThat(o.certificate().sha256()).hasSize(64);
        assertThat(o.certificate().anchorRef()).isEqualTo("anchor-1");
        verify(engine).seal(TENANT, o.certificate().sha256());

        ArgumentCaptor<OffboardingPorts.CertificateContent> content =
                ArgumentCaptor.forClass(OffboardingPorts.CertificateContent.class);
        verify(renderer).render(content.capture());
        OffboardingPorts.CertificateContent c = content.getValue();
        assertThat(c.backupsExpireAfter()).isEqualTo(now.plus(OffboardingService.BACKUP_RETENTION));
        assertThat(c.ragCollection()).isEqualTo("qualitos_tenant_x");
        assertThat(c.countsByStep()).containsOnlyKeys("QUALITY_ENGINE", "IOT_HUB", "IDENTITY", "CORE");
        assertThat(c.survivors()).isEqualTo(OffboardingService.SURVIVORS);
        assertThat(c.archiveSha256()).isEqualTo(FACTS.sha256());
        verify(journal).record(eq(OffboardingPorts.OffboardingEvent.PURGE_STARTED), eq(TENANT), anyString(),
                isNull());
        verify(journal).record(eq(OffboardingPorts.OffboardingEvent.PURGED), eq(TENANT), anyString(), anyString());
        assertThat(service(now).certificate(TENANT)).isSameAs(o.certificate());
    }

    @Test
    void while_the_engine_still_erases_the_other_steps_run_and_sync_issues_the_certificate_later() {
        exportedAndReady();
        when(engine.startPurge(TENANT)).thenReturn(purgeJob(OffboardingPorts.JobStatus.RUNNING));
        Instant now = T0.plus(Duration.ofDays(30));
        Offboarding o = service(now).startPurge(TENANT, "Acme");
        assertThat(o.status()).isEqualTo(Offboarding.Status.PURGING);
        assertThat(o.stepDone(Offboarding.Step.QUALITY_ENGINE)).isFalse();
        assertThat(o.stepDone(Offboarding.Step.CORE)).isTrue();
        assertThatThrownBy(() -> service(now).certificate(TENANT)).isInstanceOf(OffboardingStateException.class);

        when(engine.purgeJob(TENANT)).thenReturn(Optional.of(purgeJob(OffboardingPorts.JobStatus.RUNNING)));
        assertThat(service(now).sync(TENANT).status()).isEqualTo(Offboarding.Status.PURGING);
        when(engine.purgeJob(TENANT)).thenReturn(Optional.of(purgeJob(OffboardingPorts.JobStatus.DONE)));
        assertThat(service(now).sync(TENANT).status()).isEqualTo(Offboarding.Status.PURGED);
        // Une fois close, la relève ne refait rien.
        assertThat(service(now).sync(TENANT).status()).isEqualTo(Offboarding.Status.PURGED);
        verify(renderer, times(1)).render(any());
    }

    @Test
    void a_failing_step_keeps_the_finished_ones_and_the_resume_does_not_redo_them() {
        exportedAndReady();
        when(engine.startPurge(TENANT)).thenReturn(purgeJob(OffboardingPorts.JobStatus.DONE));
        when(accounts.erase(TENANT)).thenThrow(new RemoteServiceException("keycloak indisponible"));
        Instant now = T0.plus(Duration.ofDays(30));
        assertThatThrownBy(() -> service(now).startPurge(TENANT, "Acme")).isInstanceOf(RemoteServiceException.class);
        Offboarding partial = repository.findByTenant(TENANT).orElseThrow();
        assertThat(partial.failureReason()).isEqualTo("keycloak indisponible");
        assertThat(partial.stepDone(Offboarding.Step.QUALITY_ENGINE)).isTrue();
        assertThat(partial.stepDone(Offboarding.Step.IOT_HUB)).isTrue();
        assertThat(partial.stepDone(Offboarding.Step.IDENTITY)).isFalse();

        org.mockito.Mockito.reset(accounts);
        when(accounts.erase(TENANT)).thenReturn(new OffboardingPorts.AccountsErasure(0, 2));
        Offboarding done = service(now.plusSeconds(60)).startPurge(TENANT, "Acme");
        assertThat(done.status()).isEqualTo(Offboarding.Status.PURGED);
        verify(engine, times(1)).startPurge(TENANT);
        verify(iot, times(1)).purge(TENANT);
        verify(journal, times(1)).record(eq(OffboardingPorts.OffboardingEvent.PURGE_STARTED), any(), any(), any());
    }

    @Test
    void a_resume_does_not_restart_an_engine_purge_still_running_but_restarts_a_failed_one() {
        exportedAndReady();
        when(engine.startPurge(TENANT)).thenReturn(purgeJob(OffboardingPorts.JobStatus.RUNNING));
        when(accounts.erase(TENANT)).thenThrow(new RemoteServiceException("keycloak indisponible"));
        Instant now = T0.plus(Duration.ofDays(30));
        assertThatThrownBy(() -> service(now).startPurge(TENANT, "Acme")).isInstanceOf(RemoteServiceException.class);

        org.mockito.Mockito.reset(accounts);
        when(accounts.erase(TENANT)).thenReturn(new OffboardingPorts.AccountsErasure(1, 0));
        when(engine.purgeJob(TENANT)).thenReturn(Optional.of(purgeJob(OffboardingPorts.JobStatus.RUNNING)));
        Offboarding resumed = service(now).startPurge(TENANT, "Acme");
        assertThat(resumed.stepDone(Offboarding.Step.IDENTITY)).isTrue();
        assertThat(resumed.status()).isEqualTo(Offboarding.Status.PURGING);
        verify(engine, times(1)).startPurge(TENANT);

        when(engine.purgeJob(TENANT)).thenReturn(Optional.of(purgeJob(OffboardingPorts.JobStatus.FAILED)));
        when(engine.startPurge(TENANT)).thenReturn(purgeJob(OffboardingPorts.JobStatus.DONE));
        assertThat(service(now).startPurge(TENANT, "Acme").status()).isEqualTo(Offboarding.Status.PURGED);
        verify(engine, times(2)).startPurge(TENANT);
    }

    @Test
    void an_engine_refusal_at_export_keeps_the_freeze_on_record_as_a_failed_export() {
        when(engine.startExport(TENANT, writer)).thenThrow(new RemoteServiceException("moteur absent"));
        Offboarding o = service(T0).startExport(TENANT);
        assertThat(o.status()).isEqualTo(Offboarding.Status.EXPORT_FAILED);
        assertThat(o.failureReason()).isEqualTo("moteur absent");
        assertThat(repository.findByTenant(TENANT)).containsSame(o);
        verify(accounts).freeze(TENANT);
        verify(journal).record(eq(OffboardingPorts.OffboardingEvent.EXPORT_REQUESTED), eq(TENANT), anyString(),
                isNull());
    }

    @Test
    void a_failed_step_is_named_in_the_file_until_the_resume() {
        exportedAndReady();
        when(engine.startPurge(TENANT)).thenReturn(purgeJob(OffboardingPorts.JobStatus.RUNNING));
        Instant now = T0.plus(Duration.ofDays(30));
        service(now).startPurge(TENANT, "Acme");
        when(engine.purgeJob(TENANT)).thenReturn(Optional.of(
                new OffboardingPorts.PurgeJob(OffboardingPorts.JobStatus.FAILED, T0, "stockage", Map.of(), null)));
        Offboarding failed = service(now).sync(TENANT);
        assertThat(failed.status()).isEqualTo(Offboarding.Status.PURGING);
        assertThat(failed.failureReason()).contains("stockage");

        when(engine.startPurge(TENANT)).thenReturn(purgeJob(OffboardingPorts.JobStatus.DONE));
        Offboarding done = service(now).startPurge(TENANT, "Acme");
        assertThat(done.status()).isEqualTo(Offboarding.Status.PURGED);
        assertThat(done.failureReason()).isNull();
    }

    @Test
    void the_purge_and_the_certificate_without_an_offboarding_are_not_found() {
        assertThatThrownBy(() -> service(T0).startPurge(TENANT, "Acme"))
                .isInstanceOf(OffboardingNotFoundException.class);
        assertThatThrownBy(() -> service(T0).certificate(TENANT)).isInstanceOf(OffboardingNotFoundException.class);
    }

    @Test
    void sha256_is_hexadecimal() {
        assertThat(OffboardingService.sha256(new byte[0]))
                .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
        assertThat(new RemoteServiceException("x", new RuntimeException()).getCause()).isNotNull();
    }
}
