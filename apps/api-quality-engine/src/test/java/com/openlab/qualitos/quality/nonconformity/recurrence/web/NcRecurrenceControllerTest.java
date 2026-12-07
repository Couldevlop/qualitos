package com.openlab.qualitos.quality.nonconformity.recurrence.web;

import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceDto;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceService;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * LA COUCHE WEB du rapprochement de récidive.
 *
 * <p>Ce que les couches basses ne montrent pas : les paramètres obligatoires
 * sont tenus par la route, et un écart introuvable — ou qu'on n'a pas le droit
 * de voir — sort en 404 et non en 500.
 */
@Tag("web")
@WebMvcTest(controllers = NcRecurrenceController.class)
class NcRecurrenceControllerTest {

    private static final UUID NC = UUID.randomUUID();
    private static final UUID PRODUIT = UUID.randomUUID();

    @Autowired MockMvc mockMvc;
    @MockitoBean NcRecurrenceService service;

    @Test
    @WithMockUser
    @DisplayName("les écarts similaires se lisent en 200")
    void similaires200() throws Exception {
        when(service.findSimilar(any(), any(), any(), any())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/nc/recurrence/similar")
                        .param("category", "PRODUCT")
                        .param("nature", "PRD-DIM")
                        .param("productId", PRODUIT.toString()))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    @DisplayName("sans produit, la route refuse SANS appeler le service")
    void produitObligatoire() throws Exception {
        mockMvc.perform(get("/api/v1/nc/recurrence/similar")
                        .param("category", "PRODUCT")
                        .param("nature", "PRD-DIM"))
                .andExpect(status().isBadRequest());

        // Les trois criteres font le rapprochement : en manquer un
        // proposerait des ecarts qui n'ont rien a voir.
        verify(service, never()).findSimilar(any(), any(), any(), any());
    }

    @Test
    @WithMockUser
    @DisplayName("la relecture d'un écart se lit en 200")
    void relecture200() throws Exception {
        when(service.summary(NC)).thenReturn(new NcRecurrenceDto.Summary(NC,
                "Ext-NC-2026-0003", "Cote hors tolerance", null, null, null, null,
                null, List.of()));

        mockMvc.perform(get("/api/v1/nc/recurrence/{id}/summary", NC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reference").value("Ext-NC-2026-0003"));
    }

    @Test
    @WithMockUser
    @DisplayName("un écart hors portée est INTROUVABLE, et non interdit")
    void horsPortee404() throws Exception {
        when(service.summary(NC)).thenThrow(
                new NcRecurrenceNotFoundException(NC));

        // Le refus d'un lien vers un ecart qu'on n'a pas le droit de voir
        // revelerait son existence (ADR 0081).
        mockMvc.perform(get("/api/v1/nc/recurrence/{id}/summary", NC))
                .andExpect(status().isNotFound());
    }
}
