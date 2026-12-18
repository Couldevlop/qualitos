package com.openlab.qualitos.quality.procedure.infrastructure.websearch;

import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.aigateway.AiGatewayException;
import com.openlab.qualitos.quality.procedure.application.WebSearchPort.WebResult;
import com.openlab.qualitos.quality.procedure.application.WebSearchPort.WebSearchQuery;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AiServiceWebSearchAdapterTest {

    private final AiGatewayClient ai = mock(AiGatewayClient.class);
    private final AiServiceWebSearchAdapter adapter = new AiServiceWebSearchAdapter(ai);

    private static Map<String, Object> result(String title, String url, String snippet) {
        Map<String, Object> m = new HashMap<>();
        m.put("title", title);
        m.put("url", url);
        m.put("snippet", snippet);
        return m;
    }

    @Test
    @SuppressWarnings("unchecked")
    void only_closed_list_codes_are_sent() {
        when(ai.webSearchProcedure(any())).thenReturn(Map.of("results", List.of()));

        adapter.search(new WebSearchQuery(List.of("ISO_9001"), "QUA", "QUA-1", "AUTOMOBILE", "SUPPORT"));

        ArgumentCaptor<Map<String, Object>> body = ArgumentCaptor.forClass(Map.class);
        verify(ai).webSearchProcedure(body.capture());
        assertThat(body.getValue()).containsEntry("referentiels", List.of("ISO_9001"))
                .containsEntry("categorie", "QUA").containsEntry("sous_categorie", "QUA-1")
                .containsEntry("secteur", "AUTOMOBILE").containsEntry("type", "SUPPORT")
                .containsEntry("max_results", 8).hasSize(6);
    }

    @Test
    void results_are_untrusted_and_cleaned() {
        List<Object> results = new ArrayList<>();
        results.add(result("<b>Guide</b> NC\u0007", "https://exemple.org/guide", "<script>x()</script> extrait"));
        results.add(result("Pi\u00e8ge", "javascript:alert(1)", "x"));
        results.add(result("FTP", "ftp://exemple.org/a", "x"));
        results.add(result("Sans h\u00f4te", "https:///chemin", "x"));
        results.add(result("Mal form\u00e9e", "http://exa mple.org", "x"));
        results.add(result("Commande", "https://exemple.org/\u0000", "x"));
        results.add(result(null, "http://exemple.org/sans-titre", null));
        results.add(result("T".repeat(300), "https://exemple.org/long", "S".repeat(900)));
        results.add("pas une carte");
        results.add(result("X", null, "x"));
        results.add(result("X", "https://exemple.org/" + "a".repeat(2100), "x"));
        when(ai.webSearchProcedure(any())).thenReturn(Map.of("results", results));

        List<WebResult> out = adapter.search(new WebSearchQuery(null, "QUA", "QUA-AUTRE", "TOUS", "SUPPORT"));

        assertThat(out).hasSize(3);
        assertThat(out.get(0)).isEqualTo(new WebResult("Guide NC", "https://exemple.org/guide", "x() extrait"));
        assertThat(out.get(1)).isEqualTo(new WebResult("http://exemple.org/sans-titre",
                "http://exemple.org/sans-titre", ""));
        assertThat(out.get(2).title()).hasSize(200);
        assertThat(out.get(2).snippet()).hasSize(500);
    }

    @Test
    void at_most_eight_results_are_kept() {
        List<Object> results = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            results.add(result("R" + i, "https://exemple.org/" + i, ""));
        }
        when(ai.webSearchProcedure(any())).thenReturn(Map.of("results", results));
        assertThat(adapter.search(new WebSearchQuery(List.of(), "PRO", "PRO-1", "TOUS", "REALISATION"))).hasSize(8);
    }

    @Test
    void a_failure_or_an_odd_answer_gives_no_web_source() {
        when(ai.webSearchProcedure(any())).thenThrow(new AiGatewayException("ko"));
        assertThat(adapter.search(new WebSearchQuery(List.of(), "PRO", "PRO-1", "TOUS", "REALISATION"))).isEmpty();

        AiGatewayClient other = mock(AiGatewayClient.class);
        when(other.webSearchProcedure(any())).thenReturn(Map.of("results", "texte"));
        assertThat(new AiServiceWebSearchAdapter(other)
                .search(new WebSearchQuery(List.of(), "PRO", "PRO-1", "TOUS", "REALISATION"))).isEmpty();

        AiGatewayClient none = mock(AiGatewayClient.class);
        when(none.webSearchProcedure(any())).thenReturn(null);
        assertThat(new AiServiceWebSearchAdapter(none)
                .search(new WebSearchQuery(List.of(), "PRO", "PRO-1", "TOUS", "REALISATION"))).isEmpty();
    }

    @Test
    void no_query_means_no_call() {
        assertThat(adapter.search(null)).isEmpty();
        verifyNoInteractions(ai);
    }

    @Test
    void cleaning_never_splits_a_surrogate_pair() {
        String s = "a".repeat(199) + "\uD83D\uDE00";
        assertThat(AiServiceWebSearchAdapter.clean(s, 200)).hasSize(199);
        assertThat(AiServiceWebSearchAdapter.clean(null, 5)).isEmpty();
        assertThat(AiServiceWebSearchAdapter.safeUrl(null)).isNull();
        assertThat(AiServiceWebSearchAdapter.safeUrl("  ")).isNull();
        assertThat(AiServiceWebSearchAdapter.safeUrl("/relatif")).isNull();
    }
}
