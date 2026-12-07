package com.openlab.qualitos.quality.capa.recurrencemeasure.web;

import com.openlab.qualitos.quality.capa.CapaStateException;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureDto;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureNotFoundException;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureService;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * LA COUCHE WEB de la mesure par récidive.
 *
 * <p>Ce qu'elle doit tenir, et que les couches basses ne montrent pas : chaque
 * refus est TRADUIT. Un conseil cadré sur un contrôleur ne voit pas les
 * exceptions nées ailleurs, et une seule qui lui échappe sort en 500 — c'est le
 * défaut déjà corrigé deux fois sur les lots précédents, et il ne se voit que
 * depuis ici.
 */
@Tag("web")
@WebMvcTest(controllers = RecurrenceMeasureController.class)
class RecurrenceMeasureControllerTest {

    private static final UUID CAPA = UUID.randomUUID();

    @Autowired MockMvc mockMvc;
    @MockitoBean RecurrenceMeasureService service;

    @Test
    @WithMockUser
    @DisplayName("la mesure se lit en 200")
    void mesure200() throws Exception {
        when(service.measure()).thenReturn(new RecurrenceMeasureDto.Summary(0, 0, List.of()));

        mockMvc.perform(get("/api/v1/capa/recurrence-measure"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    @WithMockUser
    @DisplayName("la réponse recevable rend 204")
    void confirmation204() throws Exception {
        mockMvc.perform(post("/api/v1/capa/recurrence-measure/{id}/confirm", CAPA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"effective\":false,\"observed\":\"Deux pieces\"}"))
                .andExpect(status().isNoContent());

        verify(service).confirm(eq(CAPA), eq(false), eq("Deux pieces"));
    }

    @Test
    @WithMockUser
    @DisplayName("LE REFUS DE LA RÈGLE sort en 400, et il se lit")
    void refusEn400() throws Exception {
        doThrow(new RecurrenceMeasureValidationException(
                "Une recidive est nee APRES la cloture de la CAPA"))
                .when(service).confirm(any(), anyBoolean(), any());

        mockMvc.perform(post("/api/v1/capa/recurrence-measure/{id}/confirm", CAPA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"effective\":true}"))
                .andExpect(status().isBadRequest())
                // `userMessage` est le canal DECLARE des phrases destinees au
                // lecteur : sans lui, l'ecran affiche « Champs invalides », un
                // conseil faux puisque le formulaire est juste.
                .andExpect(jsonPath("$.userMessage").value(
                        "Une recidive est nee APRES la cloture de la CAPA"));
    }

    @Test
    @WithMockUser
    @DisplayName("hors périmètre sort en 404, et non en 403")
    void horsPerimetre404() throws Exception {
        doThrow(new RecurrenceMeasureNotFoundException("hors perimetre"))
                .when(service).confirm(any(), anyBoolean(), any());

        // Un refus distinct revelerait l'existence du dossier a qui n'a pas le
        // droit de le voir (ADR 0081).
        mockMvc.perform(post("/api/v1/capa/recurrence-measure/{id}/confirm", CAPA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"effective\":false}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser
    @DisplayName("LE REFUS DU VOISIN sort en 409, et non en 500")
    void refusDuVoisin409() throws Exception {
        // Le verdict s'ecrit par verifyEffectiveness, qui a ses propres
        // conditions -- des ecarts lies encore ouverts, par exemple. Son refus
        // nait pendant le traitement de CETTE route, et c'est le conseil du
        // socle CAPA, prioritaire, qui le traduit. Ce banc tient cette
        // dependance : le jour ou ce conseil change de portee, la route rendrait
        // un 500 pour une regle de metier, et c'est ici que ca se verrait.
        doThrow(new CapaStateException("1 linked non-conformity(ies) are still open"))
                .when(service).confirm(any(), anyBoolean(), any());

        mockMvc.perform(post("/api/v1/capa/recurrence-measure/{id}/confirm", CAPA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"effective\":true}"))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser
    @DisplayName("un corps sans réponse est refusé AVANT le service")
    void corpsSansReponse() throws Exception {
        mockMvc.perform(post("/api/v1/capa/recurrence-measure/{id}/confirm", CAPA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        // Sans contrainte, `effective` nul aurait leve une exception de
        // deballage au fond du service -- un 500 pour un corps mal forme.
        verify(service, never()).confirm(any(), anyBoolean(), any());
    }

    @Test
    @WithMockUser
    @DisplayName("un constat trop long est refusé AVANT le service")
    void constatTropLong() throws Exception {
        mockMvc.perform(post("/api/v1/capa/recurrence-measure/{id}/confirm", CAPA)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"effective\":false,\"observed\":\"" + "x".repeat(200)
                                + "\"}"))
                .andExpect(status().isBadRequest());

        verify(service, never()).confirm(any(), anyBoolean(), any());
    }
}
