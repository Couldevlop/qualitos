package com.openlab.qualitos.quality.offboarding.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.blockchain.domain.BlockchainAnchorPort;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.nonconformity.storage.InMemoryObjectStorage;
import com.openlab.qualitos.quality.offboarding.application.OffboardingPorts;
import com.openlab.qualitos.quality.offboarding.domain.ExportReceipt;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingJob;
import com.openlab.qualitos.quality.offboarding.domain.PurgeReport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OffboardingAdaptersTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @AfterEach
    void clear() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    // ------------------------------------------------------------ dépôt

    @Test
    void jobs_round_trip_through_the_jpa_entity_with_their_json_result() {
        OffboardingJobJpaRepository jpa = mock(OffboardingJobJpaRepository.class);
        OffboardingJobRepositoryAdapter adapter = new OffboardingJobRepositoryAdapter(jpa, new ObjectMapper());
        OffboardingJob export = OffboardingJob.start(UUID.randomUUID(), TENANT, OffboardingJob.Kind.EXPORT, "sa", T0);
        export.completeExport(new ExportReceipt("k", "a".repeat(64), 9, 2, "b".repeat(64), Map.of("capa", 3L)),
                T0.plusSeconds(5));
        OffboardingJob purge = OffboardingJob.start(UUID.randomUUID(), TENANT, OffboardingJob.Kind.PURGE, "sa", T0);
        purge.recordPurgeProgress(PurgeReport.empty().withDatabase(Map.of("capa", 1L),
                new PurgeReport.AuditTrailErasure(4, 1, 2)));
        OffboardingJob bare = OffboardingJob.start(UUID.randomUUID(), TENANT, OffboardingJob.Kind.EXPORT, "sa", T0);

        ArgumentCaptor<OffboardingJobJpaEntity> saved = ArgumentCaptor.forClass(OffboardingJobJpaEntity.class);
        assertThat(adapter.save(export)).isSameAs(export);
        adapter.save(purge);
        adapter.save(bare);
        verify(jpa, org.mockito.Mockito.times(3)).save(saved.capture());

        when(jpa.findFirstByTargetTenantIdAndKindOrderByStartedAtDesc(TENANT, "EXPORT"))
                .thenReturn(Optional.of(saved.getAllValues().get(0)));
        when(jpa.findFirstByTargetTenantIdAndKindOrderByStartedAtDesc(TENANT, "PURGE"))
                .thenReturn(Optional.of(saved.getAllValues().get(1)));
        when(jpa.findByStatus("RUNNING")).thenReturn(List.of(saved.getAllValues().get(1), saved.getAllValues().get(2)));

        OffboardingJob readExport = adapter.findLatest(TENANT, OffboardingJob.Kind.EXPORT).orElseThrow();
        assertThat(readExport.status()).isEqualTo(OffboardingJob.Status.DONE);
        assertThat(readExport.export()).isEqualTo(export.export());
        assertThat(readExport.finishedAt()).isEqualTo(T0.plusSeconds(5));
        OffboardingJob readPurge = adapter.findLatest(TENANT, OffboardingJob.Kind.PURGE).orElseThrow();
        assertThat(readPurge.purge().deletedRows()).containsEntry("capa", 1L);
        assertThat(readPurge.purge().auditTrail().events()).isEqualTo(4);
        assertThat(readPurge.purge().filesDone()).isFalse();
        List<OffboardingJob> running = adapter.findRunning();
        assertThat(running).hasSize(2);
        assertThat(running.get(1).export()).isNull();
        assertThat(running.get(1).purge()).isNull();
    }

    @Test
    void an_unreadable_result_is_reported() {
        OffboardingJobJpaRepository jpa = mock(OffboardingJobJpaRepository.class);
        OffboardingJobRepositoryAdapter adapter = new OffboardingJobRepositoryAdapter(jpa, new ObjectMapper());
        when(jpa.findByStatus("RUNNING")).thenReturn(List.of(new OffboardingJobJpaEntity(UUID.randomUUID(), TENANT,
                "EXPORT", "RUNNING", "sa", T0, null, null, "{pas du json")));

        assertThatThrownBy(adapter::findRunning).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void an_unwritable_result_is_reported() throws Exception {
        ObjectMapper broken = mock(ObjectMapper.class);
        when(broken.writeValueAsString(any())).thenThrow(new com.fasterxml.jackson.core.JsonProcessingException("x") { });
        OffboardingJobRepositoryAdapter adapter = new OffboardingJobRepositoryAdapter(
                mock(OffboardingJobJpaRepository.class), broken);
        OffboardingJob job = OffboardingJob.start(UUID.randomUUID(), TENANT, OffboardingJob.Kind.PURGE, "sa", T0);
        job.recordPurgeProgress(PurgeReport.empty());

        assertThatThrownBy(() -> adapter.save(job)).isInstanceOf(IllegalStateException.class);
    }

    // ------------------------------------------------------------ dépôt temporaire

    @Test
    void the_staged_part_is_written_then_discarded() throws Exception {
        TempFileStaging staging = new TempFileStaging();

        Path staged = staging.stage(new ByteArrayInputStream(new byte[] {7, 8}));
        assertThat(Files.readAllBytes(staged)).containsExactly(7, 8);
        staging.discard(staged);
        assertThat(staged).doesNotExist();
        staging.discard(staged);
    }

    @Test
    void an_unreadable_part_is_reported() {
        TempFileStaging staging = new TempFileStaging();
        java.io.InputStream failing = new java.io.InputStream() {
            @Override
            public int read() throws java.io.IOException {
                throw new java.io.IOException("coupé");
            }
        };

        assertThatThrownBy(() -> staging.stage(failing)).isInstanceOf(java.io.UncheckedIOException.class);
    }

    // ------------------------------------------------------------ fichiers

    @Test
    void the_files_of_the_tenant_and_its_archives_are_erased_and_nothing_else() {
        InMemoryObjectStorage storage = new InMemoryObjectStorage();
        storage.put("tenants/" + TENANT + "/nc/a.jpg", "image/jpeg", new byte[] {1});
        storage.put("tenants/" + TENANT + "/docs/b.pdf", "application/pdf", new byte[] {2});
        storage.put("offboarding/" + TENANT + "/export.zip", "application/zip", new byte[] {3});
        storage.put("tenants/" + UUID.randomUUID() + "/c.pdf", "application/pdf", new byte[] {4});
        StorageTenantFilesEraser eraser = new StorageTenantFilesEraser(storage);

        assertThat(eraser.nothingLeft(TENANT)).isFalse();
        OffboardingPorts.FilesErasure erased = eraser.erase(TENANT);

        assertThat(erased.files()).isEqualTo(2);
        assertThat(erased.archives()).isEqualTo(1);
        assertThat(storage.size()).isEqualTo(1);
        assertThat(eraser.nothingLeft(TENANT)).isTrue();
        assertThat(eraser.erase(TENANT)).isEqualTo(new OffboardingPorts.FilesErasure(0, 0));
    }

    @Test
    void without_storage_there_is_nothing_to_erase() {
        StorageTenantFilesEraser eraser = new StorageTenantFilesEraser(null);

        assertThat(eraser.erase(TENANT)).isEqualTo(new OffboardingPorts.FilesErasure(0, 0));
        assertThat(eraser.nothingLeft(TENANT)).isTrue();
    }

    @Test
    void an_object_that_resists_deletion_fails_the_step() {
        InMemoryObjectStorage stubborn = new InMemoryObjectStorage() {
            @Override
            public void delete(String key) {
                // l'objet reste
            }
        };
        stubborn.put("tenants/" + TENANT + "/x", "text/plain", new byte[] {1});

        assertThatThrownBy(() -> new StorageTenantFilesEraser(stubborn).erase(TENANT))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("résistent");
    }

    // ------------------------------------------------------------ lien, ancrage, acteur, IA

    @Test
    void the_archive_link_is_presigned_as_an_attachment() {
        InMemoryObjectStorage storage = new InMemoryObjectStorage();

        assertThat(new StorageArchiveLink(storage).link("offboarding/x.zip", Duration.ofMinutes(5), "x.zip"))
                .isNotNull();
        assertThatThrownBy(() -> new StorageArchiveLink(null).link("k", Duration.ofMinutes(5), "x.zip"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void the_certificate_is_anchored_on_the_platform_chain_never_the_tenant_one() {
        BlockchainAnchorPort blockchain = mock(BlockchainAnchorPort.class);
        AtomicReference<String> scope = new AtomicReference<>();
        when(blockchain.submitRoot(eq(PlatformCertificateAnchor.PLATFORM), eq("d".repeat(64)))).thenAnswer(i -> {
            scope.set(TenantContext.getTenantId());
            return "receipt-9";
        });

        assertThat(new PlatformCertificateAnchor(blockchain).anchor("d".repeat(64))).isEqualTo("receipt-9");
        assertThat(scope.get()).isEqualTo(new UUID(0L, 0L).toString());
        assertThat(TenantContext.hasTenant()).isFalse();
    }

    @Test
    void the_actor_is_the_subject_of_the_token() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("editeur-1").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

        assertThat(new JwtActorProvider().currentActor()).isEqualTo("editeur-1");
    }

    @Test
    void no_token_no_actor() {
        assertThatThrownBy(() -> new JwtActorProvider().currentActor()).isInstanceOf(IllegalStateException.class);
        Jwt anonymous = Jwt.withTokenValue("t").header("alg", "none").claim("x", "y").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(anonymous));
        assertThatThrownBy(() -> new JwtActorProvider().currentActor()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void the_rag_collection_is_forgotten_through_the_gateway() {
        AiGatewayClient client = mock(AiGatewayClient.class);
        when(client.forgetRagCollection(TENANT)).thenReturn("tenant_x");

        assertThat(new AiRagCollectionEraser(client).forget(TENANT)).isEqualTo("tenant_x");
    }

    // ------------------------------------------------------------ archive

    @Test
    void archive_helpers_hash_and_explain() {
        assertThat(ZipTenantArchiveAdapter.sha256("abc".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(ZipTenantArchiveAdapter.archivePrefix(TENANT)).isEqualTo("offboarding/" + TENANT + "/");
        assertThat(ZipTenantArchiveAdapter.filesPrefix(TENANT)).isEqualTo("tenants/" + TENANT + "/");
        assertThat(ZipTenantArchiveAdapter.readme(TENANT, T0)).contains(TENANT.toString()).contains("manifest.json");
    }

    @Test
    void no_archive_without_storage() {
        ZipTenantArchiveAdapter adapter = new ZipTenantArchiveAdapter(mock(DataSource.class), null, null,
                new ObjectMapper());

        assertThatThrownBy(() -> adapter.build(TENANT, Path.of("x"), T0)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void a_satellite_entry_outside_the_allowed_folders_is_refused_before_any_read() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        InMemoryObjectStorage storage = new InMemoryObjectStorage();
        ZipTenantArchiveAdapter adapter = new ZipTenantArchiveAdapter(dataSource, storage, null, new ObjectMapper());
        Path part = Files.createTempFile("part-", ".zip");
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
                zip.putNextEntry(new ZipEntry("db/api-core/"));
                zip.closeEntry();
                zip.putNextEntry(new ZipEntry("../evil.sh"));
                zip.write(1);
                zip.closeEntry();
            }
            Files.write(part, bytes.toByteArray());

            assertThatThrownBy(() -> adapter.build(TENANT, part, T0))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("../evil.sh");
            verifyNoInteractions(dataSource);
            assertThat(storage.size()).isZero();
        } finally {
            Files.deleteIfExists(part);
        }
    }

    @Test
    void a_missing_satellite_part_is_reported() {
        ZipTenantArchiveAdapter adapter = new ZipTenantArchiveAdapter(mock(DataSource.class),
                new InMemoryObjectStorage(), null, new ObjectMapper());

        assertThatThrownBy(() -> adapter.build(TENANT, Path.of("absent-" + UUID.randomUUID() + ".zip"), T0))
                .isInstanceOf(java.io.UncheckedIOException.class);
    }

    @Test
    void the_hashing_stream_counts_and_hashes_byte_by_byte_too() throws Exception {
        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        ZipTenantArchiveAdapter.HashingStream s = new ZipTenantArchiveAdapter.HashingStream(sink);
        s.write('a');
        s.write("bc".getBytes(StandardCharsets.UTF_8), 0, 2);
        s.close();

        ZipTenantArchiveAdapter.ManifestEntry e = s.entry("x");
        assertThat(e.size()).isEqualTo(3);
        assertThat(e.sha256()).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(sink.toString(StandardCharsets.UTF_8)).isEqualTo("abc");
    }
}
