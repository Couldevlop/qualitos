package com.openlab.qualitos.quality.procedure.infrastructure.grounding;

import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.aigateway.AiGatewayException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.docs.Document;
import com.openlab.qualitos.quality.docs.DocumentStatus;
import com.openlab.qualitos.quality.docs.DocumentVersion;
import com.openlab.qualitos.quality.docs.VersionStatus;
import com.openlab.qualitos.quality.procedure.application.GedGroundingPort.GroundingPassage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GedRagGroundingAdapterTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");

    private final AiGatewayClient ai = mock(AiGatewayClient.class);
    private final PublishedGedVersionQuery versions = mock(PublishedGedVersionQuery.class);
    private final ProcedureRagIngestionJpaRepository ingestions = mock(ProcedureRagIngestionJpaRepository.class);
    private final GedTextExtractor extractor = mock(GedTextExtractor.class);
    private final GedRagGroundingAdapter adapter = new GedRagGroundingAdapter(ai, versions, ingestions, extractor,
            Clock.fixed(NOW, ZoneOffset.UTC));

    record Label(UUID getVersionId, String getCode, String getTitle)
            implements PublishedGedVersionQuery.PublishedVersionLabel {
    }

    @BeforeEach
    void setUp() {
        TenantContext.setTenantId(TENANT.toString());
    }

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

    private static Map<String, Object> hit(String id, double score, String excerpt) {
        Map<String, Object> m = new HashMap<>();
        m.put("document_id", id);
        m.put("score", score);
        m.put("excerpt", excerpt);
        return m;
    }

    @Test
    @SuppressWarnings("unchecked")
    void published_versions_are_fed_once_then_the_corpus_is_queried() {
        UUID withText = UUID.randomUUID();
        UUID empty = UUID.randomUUID();
        DocumentVersion a = version(withText, "PR-QUA-002", "Audits internes", 3);
        DocumentVersion b = version(empty, "FO-QUA-001", "Formulaire", 1);
        when(versions.findPublishedNotIngested(eq(TENANT), eq(VersionStatus.PUBLISHED), eq(DocumentStatus.ACTIVE), any()))
                .thenReturn(List.of(a, b));
        when(extractor.text(a)).thenReturn("Texte de la proc\u00e9dure d'audit");
        when(extractor.text(b)).thenReturn("  ");
        when(ai.ragRetrieve(anyString(), anyInt())).thenReturn(Map.of("documents", List.of()));

        assertThat(adapter.passages("audits internes", 5)).isEmpty();

        ArgumentCaptor<List<Map<String, Object>>> sources = ArgumentCaptor.forClass(List.class);
        verify(ai).ragIngest(sources.capture());
        assertThat(sources.getValue()).singleElement().satisfies(s -> assertThat(s)
                .containsEntry("source_id", "ged-" + withText)
                .containsEntry("title", "PR-QUA-002 \u2014 Audits internes")
                .containsEntry("licence", "tenant-owned").containsEntry("origin", "qualitos.documents")
                .containsEntry("version", "3").containsEntry("content", "Texte de la proc\u00e9dure d'audit"));
        ArgumentCaptor<List<ProcedureRagIngestionJpaEntity>> saved = ArgumentCaptor.forClass(List.class);
        verify(ingestions).recordAll(saved.capture());
        assertThat(saved.getValue()).extracting(ProcedureRagIngestionJpaEntity::getDocumentVersionId)
                .containsExactly(withText, empty);
        assertThat(saved.getValue()).allSatisfy(e -> {
            assertThat(e.getTenantId()).isEqualTo(TENANT);
            assertThat(e.getIngestedAt()).isEqualTo(NOW);
            assertThat(e.getContentSha256()).hasSize(64);
            assertThat(e.getId()).isNotNull();
        });
    }

    @Test
    void only_empty_texts_are_recorded_without_calling_ingest() {
        DocumentVersion b = version(UUID.randomUUID(), "FO-1", "F", 1);
        when(versions.findPublishedNotIngested(any(), any(), any(), any())).thenReturn(List.of(b));
        when(extractor.text(b)).thenReturn("");
        when(ai.ragRetrieve(anyString(), anyInt())).thenReturn(Map.of());

        assertThat(adapter.passages("x", 3)).isEmpty();
        verify(ai, never()).ragIngest(anyList());
        verify(ingestions).recordAll(anyList());
    }

    @Test
    void a_failed_ingestion_is_not_recorded_and_the_query_still_runs() {
        DocumentVersion a = version(UUID.randomUUID(), "PR-1", "P", 1);
        when(versions.findPublishedNotIngested(any(), any(), any(), any())).thenReturn(List.of(a));
        when(extractor.text(a)).thenReturn("texte");
        when(ai.ragIngest(anyList())).thenThrow(new AiGatewayException("down"));
        when(ai.ragRetrieve(anyString(), anyInt())).thenReturn(Map.of("documents", "pas une liste"));

        assertThat(adapter.passages("x", 3)).isEmpty();
        verify(ingestions, never()).recordAll(anyList());
    }

    @Test
    void hits_are_mapped_to_their_current_published_document() {
        UUID v1 = UUID.randomUUID();
        UUID v2 = UUID.randomUUID();
        when(versions.findPublishedNotIngested(any(), any(), any(), any())).thenReturn(List.of());
        when(ai.ragRetrieve(anyString(), anyInt())).thenReturn(Map.of("documents", List.of(
                hit("ged-" + v1 + "#0", 0.8, "Premier\u0000 extrait"),
                hit("ged-" + v1 + "#1", 0.9, "Meilleur " + "e".repeat(700)),
                hit("ged-" + v2 + "#0", 0.7, "Remplac\u00e9e depuis"),
                hit("eurlex-1#0", 0.95, "Hors GED"),
                hit("ged-pas-un-uuid#0", 0.9, "x"),
                "pas une carte")));
        when(versions.findPublishedLabels(eq(TENANT), anyCollection(), eq(VersionStatus.PUBLISHED),
                eq(DocumentStatus.ACTIVE))).thenReturn(List.of(new Label(v1, "PR-QUA-002", "Audits internes")));

        List<GroundingPassage> out = adapter.passages("  audits  ", 5);

        assertThat(out).singleElement().satisfies(p -> {
            assertThat(p.documentCode()).isEqualTo("PR-QUA-002");
            assertThat(p.documentTitle()).isEqualTo("Audits internes");
            assertThat(p.score()).isEqualTo(0.9);
            assertThat(p.excerpt()).startsWith("Meilleur").hasSize(600);
        });
        verify(ai).ragRetrieve("audits", 15);
        verify(ai, never()).ragQuery(anyString(), anyInt());
        verify(ai, never()).ragIngest(anyList());
    }

    /** Les fragments d'une version remplacée, mieux classés, n'évincent pas le passage en vigueur. */
    @Test
    void superseded_versions_ranked_first_do_not_crowd_out_the_current_one() {
        UUID old1 = UUID.randomUUID();
        UUID old2 = UUID.randomUUID();
        UUID current = UUID.randomUUID();
        when(versions.findPublishedNotIngested(any(), any(), any(), any())).thenReturn(List.of());
        when(ai.ragRetrieve(anyString(), anyInt())).thenReturn(Map.of("documents", List.of(
                hit("ged-" + old1 + "#0", 0.99, "ancienne r\u00e9daction"),
                hit("ged-" + old2 + "#0", 0.98, "plus ancienne encore"),
                hit("ged-" + current + "#0", 0.6, "r\u00e9daction en vigueur"))));
        when(versions.findPublishedLabels(any(), anyCollection(), any(), any()))
                .thenReturn(List.of(new Label(current, "PR-QUA-002", "Audits internes")));

        assertThat(adapter.passages("audits", 1)).singleElement()
                .satisfies(p -> assertThat(p.excerpt()).isEqualTo("r\u00e9daction en vigueur"));
        verify(ai).ragRetrieve("audits", 3);
    }

    @Test
    void the_limit_is_bounded_and_honoured() {
        UUID v1 = UUID.randomUUID();
        UUID v2 = UUID.randomUUID();
        when(versions.findPublishedNotIngested(any(), any(), any(), any())).thenReturn(List.of());
        when(ai.ragRetrieve(anyString(), anyInt())).thenReturn(Map.of("documents", List.of(
                hit("ged-" + v1, 0.9, "a"), hit("ged-" + v2 + "#3", 0.8, null))));
        when(versions.findPublishedLabels(any(), anyCollection(), any(), any())).thenReturn(List.of(
                new Label(v1, "A", "A"), new Label(v2, "B", "B")));

        assertThat(adapter.passages("q", 0)).hasSize(1);
        verify(ai).ragRetrieve("q", 3);
        assertThat(adapter.passages("q".repeat(3000), 50)).hasSize(2);
        verify(ai).ragRetrieve("q".repeat(2000), 20);
    }

    @Test
    void failures_and_missing_context_give_no_passage() {
        when(versions.findPublishedNotIngested(any(), any(), any(), any())).thenThrow(new IllegalStateException("db"));
        when(ai.ragRetrieve(anyString(), anyInt())).thenThrow(new AiGatewayException("down"));
        assertThat(adapter.passages("x", 3)).isEmpty();

        GedRagGroundingAdapter other = new GedRagGroundingAdapter(ai, versions, ingestions, extractor, Clock.systemUTC());
        UUID v1 = UUID.randomUUID();
        AiGatewayClient ai2 = mock(AiGatewayClient.class);
        PublishedGedVersionQuery q2 = mock(PublishedGedVersionQuery.class);
        when(q2.findPublishedNotIngested(any(), any(), any(), any())).thenReturn(List.of());
        when(ai2.ragRetrieve(anyString(), anyInt())).thenReturn(Map.of("documents", List.of(hit("ged-" + v1, 1, "x"))));
        when(q2.findPublishedLabels(any(), anyCollection(), any(), any())).thenThrow(new IllegalStateException("db"));
        assertThat(new GedRagGroundingAdapter(ai2, q2, ingestions, extractor, Clock.systemUTC()).passages("x", 3)).isEmpty();
        assertThat(other).isNotNull();

        assertThat(adapter.passages("  ", 3)).isEmpty();
        assertThat(adapter.passages(null, 3)).isEmpty();
        TenantContext.clear();
        AiGatewayClient untouched = mock(AiGatewayClient.class);
        assertThat(new GedRagGroundingAdapter(untouched, versions, ingestions, extractor, Clock.systemUTC())
                .passages("x", 3)).isEmpty();
        verifyNoInteractions(untouched);
    }

    @Test
    void identifiers_and_excerpts_are_parsed_defensively() {
        UUID id = UUID.randomUUID();
        assertThat(GedRagGroundingAdapter.versionId("ged-" + id + "#2")).isEqualTo(id);
        assertThat(GedRagGroundingAdapter.versionId("ged-" + id)).isEqualTo(id);
        assertThat(GedRagGroundingAdapter.versionId(null)).isNull();
        assertThat(GedRagGroundingAdapter.versionId("autre")).isNull();
        assertThat(GedRagGroundingAdapter.excerpt(null)).isEmpty();
        assertThat(GedRagGroundingAdapter.sha256("")).isEqualTo(
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    }

    @Test
    void a_version_without_document_still_feeds_with_an_empty_title() {
        DocumentVersion v = new DocumentVersion();
        v.setId(UUID.randomUUID());
        v.setVersionNumber(1);
        when(versions.findPublishedNotIngested(any(), any(), any(), any())).thenReturn(List.of(v));
        when(extractor.text(v)).thenReturn("texte");
        when(ai.ragRetrieve(anyString(), anyInt())).thenReturn(null);
        assertThat(adapter.passages("x", 3)).isEmpty();
        verify(ai).ragIngest(anyList());
    }
}
