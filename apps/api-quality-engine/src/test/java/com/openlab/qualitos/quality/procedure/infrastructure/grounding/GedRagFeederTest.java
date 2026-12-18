package com.openlab.qualitos.quality.procedure.infrastructure.grounding;

import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.aigateway.AiGatewayException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.docs.Document;
import com.openlab.qualitos.quality.docs.DocumentStatus;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.docs.VersionStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GedRagFeederTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");

    /** Un exécuteur pilotable : il garde les tâches, le test les lance. */
    static final class HeldExecutor extends AbstractExecutorService {
        final List<Runnable> held = new ArrayList<>();
        boolean reject;
        boolean shutdown;

        @Override
        public void execute(Runnable command) {
            if (reject) {
                throw new RejectedExecutionException("plein");
            }
            held.add(command);
        }

        void runAll() {
            List<Runnable> now = new ArrayList<>(held);
            held.clear();
            now.forEach(Runnable::run);
        }

        @Override
        public void shutdown() {
            shutdown = true;
        }

        @Override
        public List<Runnable> shutdownNow() {
            shutdown = true;
            return List.of();
        }

        @Override
        public boolean isShutdown() {
            return shutdown;
        }

        @Override
        public boolean isTerminated() {
            return shutdown;
        }

        @Override
        public boolean awaitTermination(long timeout, TimeUnit unit) {
            return true;
        }
    }

    private final AiGatewayClient ai = mock(AiGatewayClient.class);
    private final PublishedGedVersionQuery versions = mock(PublishedGedVersionQuery.class);
    private final ProcedureRagIngestionJpaRepository ingestions = mock(ProcedureRagIngestionJpaRepository.class);
    private final GedTextExtractor extractor = mock(GedTextExtractor.class);
    private final HeldExecutor executor = new HeldExecutor();
    private final GedRagFeeder feeder = new GedRagFeeder(ai, versions, ingestions, extractor,
            Clock.fixed(NOW, ZoneOffset.UTC), executor);

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private static DocumentVersion version(UUID id, String code, String title, int number) {
        Document d = new Document();
        d.setCode(code);
        d.setTitle(title);
        DocumentVersion v = new DocumentVersion();
        v.setId(id);
        v.setDocument(d);
        v.setVersionNumber(number);
        return v;
    }

    private List<ProcedureRagIngestionJpaEntity> savedRows() {
        ArgumentCaptor<ProcedureRagIngestionJpaEntity> rows = ArgumentCaptor.forClass(ProcedureRagIngestionJpaEntity.class);
        verify(ingestions, org.mockito.Mockito.atLeast(0)).save(rows.capture());
        return rows.getAllValues();
    }

    @Test
    void a_request_returns_at_once_and_runs_once_per_tenant_in_the_background() {
        feeder.request(TENANT);
        feeder.request(TENANT);

        assertThat(executor.held).hasSize(1);
        verify(versions, never()).findDueForIngestion(any(), any(), any(), any(), anyInt(), any());

        UUID[] seen = new UUID[1];
        when(versions.findDueForIngestion(any(), any(), any(), any(), anyInt(), any())).thenAnswer(inv -> {
            seen[0] = UUID.fromString(TenantContext.getTenantId());
            return List.of();
        });
        executor.runAll();

        // Le client est posé pour la tâche (RLS, en-tête de la passerelle), puis retiré.
        assertThat(seen[0]).isEqualTo(TENANT);
        assertThat(TenantContext.hasTenant()).isFalse();
        verify(versions).findDueForIngestion(eq(TENANT), eq(VersionStatus.PUBLISHED), eq(DocumentStatus.ACTIVE),
                eq(NOW), eq(GedRagFeeder.MAX_ATTEMPTS), any());

        feeder.request(TENANT);
        assertThat(executor.held).hasSize(1);
    }

    @Test
    void a_full_queue_drops_the_request_and_a_later_one_is_accepted() {
        executor.reject = true;
        feeder.request(TENANT);
        assertThat(executor.held).isEmpty();

        executor.reject = false;
        feeder.request(TENANT);
        assertThat(executor.held).hasSize(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void each_version_is_ingested_alone_and_one_failure_does_not_sink_the_others() {
        UUID ok = UUID.randomUUID();
        UUID broken = UUID.randomUUID();
        UUID empty = UUID.randomUUID();
        DocumentVersion a = version(ok, "PR-QUA-002", "Audits internes", 3);
        DocumentVersion b = version(broken, "PR-QUA-003", "Cassé", 1);
        DocumentVersion c = version(empty, "FO-QUA-001", "Formulaire", 1);
        when(versions.findDueForIngestion(any(), any(), any(), any(), anyInt(), any())).thenReturn(List.of(a, b, c));
        when(extractor.text(a)).thenReturn("Texte de la proc\u00e9dure d'audit");
        when(extractor.text(b)).thenReturn("texte cass\u00e9");
        when(extractor.text(c)).thenReturn("  ");
        when(ai.ragIngest(anyList())).thenAnswer(inv -> {
            List<Map<String, Object>> sources = inv.getArgument(0);
            if (sources.get(0).get("source_id").equals("ged-" + broken)) {
                throw new AiGatewayException("down");
            }
            return Map.of();
        });
        when(ingestions.findByTenantIdAndDocumentVersionId(any(), any())).thenReturn(Optional.empty());

        feeder.run(TENANT);

        ArgumentCaptor<List<Map<String, Object>>> sources = ArgumentCaptor.forClass(List.class);
        verify(ai, times(2)).ragIngest(sources.capture());
        assertThat(sources.getAllValues().get(0)).singleElement().satisfies(s -> assertThat(s)
                .containsEntry("source_id", "ged-" + ok)
                .containsEntry("title", "PR-QUA-002 \u2014 Audits internes")
                .containsEntry("licence", "tenant-owned").containsEntry("origin", "qualitos.documents")
                .containsEntry("version", "3").containsEntry("content", "Texte de la proc\u00e9dure d'audit"));
        List<ProcedureRagIngestionJpaEntity> rows = savedRows();
        assertThat(rows).extracting(ProcedureRagIngestionJpaEntity::getDocumentVersionId)
                .containsExactly(ok, broken, empty);
        assertThat(rows.get(0).getStatus()).isEqualTo("INGESTED");
        assertThat(rows.get(0).getContentSha256()).hasSize(64);
        assertThat(rows.get(0).getNextAttemptAt()).isNull();
        assertThat(rows.get(1).getStatus()).isEqualTo("FAILED");
        assertThat(rows.get(1).getAttempts()).isEqualTo(1);
        assertThat(rows.get(1).getContentSha256()).isEmpty();
        assertThat(rows.get(1).getNextAttemptAt()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
        // Un texte vide est « versé » sans appel : rien à indexer, rien à reproposer.
        assertThat(rows.get(2).getStatus()).isEqualTo("INGESTED");
        assertThat(rows).allSatisfy(r -> {
            assertThat(r.getTenantId()).isEqualTo(TENANT);
            assertThat(r.getIngestedAt()).isEqualTo(NOW);
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    void an_ingested_version_purges_the_earlier_versions_of_its_document() {
        UUID docId = UUID.randomUUID();
        UUID current = UUID.randomUUID();
        UUID blankId = UUID.randomUUID();
        DocumentVersion v = version(current, "PR-QUA-002", "Audits internes", 4);
        v.getDocument().setId(docId);
        DocumentVersion blank = version(blankId, "FO-QUA-001", "Formulaire", 2);
        UUID blankDoc = UUID.randomUUID();
        blank.getDocument().setId(blankDoc);
        when(versions.findDueForIngestion(any(), any(), any(), any(), anyInt(), any())).thenReturn(List.of(v, blank));
        when(extractor.text(v)).thenReturn("Texte en vigueur");
        when(extractor.text(blank)).thenReturn(" ");
        when(ingestions.findByTenantIdAndDocumentVersionId(any(), any())).thenReturn(Optional.empty());

        feeder.run(TENANT);

        ArgumentCaptor<List<Map<String, Object>>> sources = ArgumentCaptor.forClass(List.class);
        verify(ai).ragIngest(sources.capture());
        assertThat(sources.getValue().get(0)).containsEntry("document", "ged-document-" + docId);
        // Indexer d'abord, purger ensuite : le document n'est jamais absent du corpus.
        org.mockito.InOrder order = org.mockito.Mockito.inOrder(ai);
        order.verify(ai).ragIngest(anyList());
        order.verify(ai).ragPurge("ged-document-" + docId, "ged-" + current);
        // Une nouvelle version sans texte retire tout de même l'ancienne, qui n'est plus en vigueur.
        verify(ai).ragPurge("ged-document-" + blankDoc, "ged-" + blankId);
        assertThat(savedRows()).extracting(ProcedureRagIngestionJpaEntity::getStatus)
                .containsExactly("INGESTED", "INGESTED");
    }

    @Test
    void a_failed_purge_records_the_version_as_failed_so_it_is_retried() {
        UUID id = UUID.randomUUID();
        DocumentVersion v = version(id, "PR-1", "P", 2);
        v.getDocument().setId(UUID.randomUUID());
        when(versions.findDueForIngestion(any(), any(), any(), any(), anyInt(), any())).thenReturn(List.of(v));
        when(extractor.text(v)).thenReturn("texte");
        org.mockito.Mockito.doThrow(new AiGatewayException("down")).when(ai).ragPurge(any(), any());
        when(ingestions.findByTenantIdAndDocumentVersionId(any(), any())).thenReturn(Optional.empty());

        feeder.run(TENANT);

        assertThat(savedRows()).singleElement().satisfies(r -> {
            assertThat(r.getStatus()).isEqualTo("FAILED");
            assertThat(r.getAttempts()).isEqualTo(1);
        });
    }

    @Test
    void a_version_without_document_is_not_purged() {
        DocumentVersion v = new DocumentVersion();
        v.setId(UUID.randomUUID());
        v.setVersionNumber(1);
        when(versions.findDueForIngestion(any(), any(), any(), any(), anyInt(), any())).thenReturn(List.of(v));
        when(extractor.text(v)).thenReturn("texte");
        when(ingestions.findByTenantIdAndDocumentVersionId(any(), any())).thenReturn(Optional.empty());

        feeder.run(TENANT);

        verify(ai).ragIngest(anyList());
        verify(ai, never()).ragPurge(any(), any());
    }

    @Test
    void a_new_failure_doubles_the_wait() {
        UUID id = UUID.randomUUID();
        DocumentVersion v = version(id, "PR-1", "P", 1);
        ProcedureRagIngestionJpaEntity previous = new ProcedureRagIngestionJpaEntity(UUID.randomUUID(), TENANT, id);
        previous.failed(NOW.minusSeconds(3600), NOW.minusSeconds(60));
        previous.failed(NOW.minusSeconds(60), NOW.minusSeconds(1));
        when(versions.findDueForIngestion(any(), any(), any(), any(), anyInt(), any())).thenReturn(List.of(v));
        when(extractor.text(v)).thenThrow(new IllegalStateException("fichier illisible"));
        when(ingestions.findByTenantIdAndDocumentVersionId(TENANT, id)).thenReturn(Optional.of(previous));

        feeder.run(TENANT);

        assertThat(previous.getAttempts()).isEqualTo(3);
        assertThat(previous.getNextAttemptAt()).isEqualTo(NOW.plus(Duration.ofMinutes(60)));
        verify(ingestions).save(previous);
        verify(ai, never()).ragIngest(anyList());
    }

    @Test
    void the_backoff_is_bounded() {
        assertThat(GedRagFeeder.nextAttempt(1, NOW)).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
        assertThat(GedRagFeeder.nextAttempt(2, NOW)).isEqualTo(NOW.plus(Duration.ofMinutes(30)));
        assertThat(GedRagFeeder.nextAttempt(0, NOW)).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
        assertThat(GedRagFeeder.nextAttempt(99, NOW)).isEqualTo(NOW.plus(Duration.ofMinutes(15L << 5)));
    }

    @Test
    void failures_of_the_registry_or_the_query_are_contained() {
        DocumentVersion v = new DocumentVersion();
        v.setId(UUID.randomUUID());
        v.setVersionNumber(1);
        when(versions.findDueForIngestion(any(), any(), any(), any(), anyInt(), any())).thenReturn(List.of(v));
        when(extractor.text(v)).thenReturn("texte");
        when(ingestions.findByTenantIdAndDocumentVersionId(any(), any())).thenThrow(new IllegalStateException("db"));

        feeder.request(TENANT);
        executor.runAll();

        // Sans document, le titre est vide ; l'échec du registre ne remonte pas.
        ArgumentCaptor<List<Map<String, Object>>> sources = ArgumentCaptor.forClass(List.class);
        verify(ai).ragIngest(sources.capture());
        assertThat(sources.getValue().get(0)).containsEntry("title", "");

        when(versions.findDueForIngestion(any(), any(), any(), any(), anyInt(), any()))
                .thenThrow(new IllegalStateException("db"));
        feeder.request(TENANT);
        executor.runAll();
        assertThat(TenantContext.hasTenant()).isFalse();
        // L'échec a libéré le client : une nouvelle demande est acceptée.
        feeder.request(TENANT);
        assertThat(executor.held).hasSize(1);
    }

    @Test
    void the_default_executor_runs_on_a_daemon_thread_and_stops_with_the_context() throws Exception {
        GedRagFeeder real = new GedRagFeeder(ai, versions, ingestions, extractor, Clock.systemUTC());
        java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
        Thread[] thread = new Thread[1];
        when(versions.findDueForIngestion(any(), any(), any(), any(), anyInt(), any())).thenAnswer(inv -> {
            thread[0] = Thread.currentThread();
            done.countDown();
            return List.of();
        });
        real.request(TENANT);
        assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(thread[0].isDaemon()).isTrue();
        assertThat(thread[0].getName()).isEqualTo("procedure-ged-rag-feed");
        real.stop();

        feeder.stop();
        assertThat(executor.isShutdown()).isTrue();
        assertThat(GedRagFeeder.sha256("")).isEqualTo(
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    }
}
