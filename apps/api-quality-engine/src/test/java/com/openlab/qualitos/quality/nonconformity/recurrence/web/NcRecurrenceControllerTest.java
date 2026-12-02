package com.openlab.qualitos.quality.nonconformity.recurrence.web;

import com.openlab.qualitos.quality.nonconformity.recurrence.application.RecurrenceService;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.SimilarNcPort;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("web")
@WebMvcTest(controllers = NcRecurrenceController.class)
class NcRecurrenceControllerTest {

    private static final UUID PRODUIT = UUID.randomUUID();
    private static final UUID PRECEDENT = UUID.randomUUID();

    @Autowired MockMvc mockMvc;
    @MockitoBean RecurrenceService service;

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    @DisplayName("la liste rend la reference ET le titre : une reference seule ne se relit pas")
    void laListeRendLaReferenceEtLeTitre() throws Exception {
        when(service.findSimilar(eq("PRODUCT"), eq("SURFACE_DEFECT"), eq(PRODUIT), isNull()))
                .thenReturn(List.of(new SimilarNcPort.SimilarNc(PRECEDENT, "Ext-NC-2026-0021",
                        "Micro-rayures sur capot, aspect non conforme", "MINOR", "CP-118 — Capot")));

        mockMvc.perform(get("/api/v1/nc/recurrence/similar")
                        .param("category", "PRODUCT")
                        .param("subcategoryCode", "SURFACE_DEFECT")
                        .param("productId", PRODUIT.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reference").value("Ext-NC-2026-0021"))
                .andExpect(jsonPath("$[0].title").value("Micro-rayures sur capot, aspect non conforme"))
                .andExpect(jsonPath("$[0].severity").value("MINOR"))
                .andExpect(jsonPath("$[0].productLabel").value("CP-118 — Capot"));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    @DisplayName("sans critere, la liste est vide et rien n'est cherche")
    void sansCritereLaListeEstVide() throws Exception {
        when(service.findSimilar(isNull(), isNull(), isNull(), isNull())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/nc/recurrence/similar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    @DisplayName("un ecart deja cree se transmet pour ne pas se proposer a lui-meme")
    void lEcartACreerSeTransmet() throws Exception {
        UUID encours = UUID.randomUUID();
        when(service.findSimilar(any(), any(), any(), any())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/nc/recurrence/similar")
                        .param("category", "PRODUCT")
                        .param("subcategoryCode", "SURFACE_DEFECT")
                        .param("productId", PRODUIT.toString())
                        .param("excludeNcId", encours.toString()))
                .andExpect(status().isOk());

        verify(service).findSimilar("PRODUCT", "SURFACE_DEFECT", PRODUIT, encours);
    }
}
