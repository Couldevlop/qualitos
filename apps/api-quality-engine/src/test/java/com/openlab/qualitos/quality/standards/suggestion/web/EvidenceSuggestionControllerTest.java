package com.openlab.qualitos.quality.standards.suggestion.web;

import com.openlab.qualitos.quality.common.MethodSecurityTestConfig;
import com.openlab.qualitos.quality.standards.suggestion.application.EvidenceSuggestionService;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionDto;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLinkType;
import com.openlab.qualitos.quality.standards.suggestion.domain.RefusalReason;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStateException;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStatus;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionVerdict;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("web")
@WebMvcTest(controllers = EvidenceSuggestionController.class)
@Import({MethodSecurityTestConfig.class, EvidenceSuggestionExceptionHandler.class})
class EvidenceSuggestionControllerTest {

    static final String BASE = "/api/v1/standards/evidence-suggestions";
    static final UUID ID = UUID.randomUUID();

    @Autowired MockMvc mockMvc;
    @MockitoBean EvidenceSuggestionService service;

    static SuggestionDto.SuggestionView view(SuggestionStatus status) {
        return new SuggestionDto.SuggestionView(ID, status, UUID.randomUUID(), UUID.randomUUID(),
                "Politique qualité v3.2", UUID.randomUUID(), 3, "PUBLISHED", true,
                "iso-9001", "5.2", "iso-14001", "5.2", CatalogueLinkType.EQUIVALENT,
                SuggestionVerdict.PARTIAL, 92, "Pourquoi", "Nous nous engageons", 1,
                List.of("Prévention des pollutions"), false, Instant.parse("2026-12-18T09:00:00Z"), null, null);
    }

    @Test
    @WithMockUser
    void l_ecran_se_lit_filtre_par_norme_cible() throws Exception {
        when(service.overview("iso-14001")).thenReturn(new SuggestionDto.Overview(
                List.of(view(SuggestionStatus.PENDING)), List.of(), List.of(), List.of(),
                new SuggestionDto.Counters(1, 0, 1), new SuggestionDto.Compliance(64, 9), List.of("iso-14001")));

        mockMvc.perform(get(BASE).param("targetStandard", "iso-14001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pending[0].verdict").value("PARTIAL"))
                .andExpect(jsonPath("$.pending[0].missing[0]").value("Prévention des pollutions"))
                .andExpect(jsonPath("$.compliance.provenPercent").value(64))
                .andExpect(jsonPath("$.compliance.pendingPoints").value(9))
                .andExpect(jsonPath("$.counters.pendingPartial").value(1));
    }

    @Test
    void sans_jeton_rien_ne_se_lit() throws Exception {
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser
    void tout_utilisateur_lance_l_analyse_de_la_preuve_qu_il_vient_de_poser() throws Exception {
        UUID adoption = UUID.randomUUID();
        UUID evidence = UUID.randomUUID();
        when(service.analyze(adoption, evidence)).thenReturn(
                new SuggestionDto.AnalysisResult(SuggestionDto.AnalysisOutcome.PROPOSED, 2, 1));

        mockMvc.perform(post(BASE + "/analyze").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adoptionId\":\"" + adoption + "\",\"evidenceId\":\"" + evidence + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("PROPOSED"))
                .andExpect(jsonPath("$.proposed").value(2))
                .andExpect(jsonPath("$.tooWeak").value(1));
    }

    @Test
    @WithMockUser
    void une_analyse_sans_preuve_est_refusee() throws Exception {
        mockMvc.perform(post(BASE + "/analyze").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adoptionId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isBadRequest());
        verify(service, never()).analyze(any(), any());
    }

    @Test
    @WithMockUser
    void une_preuve_inconnue_repond_404() throws Exception {
        UUID adoption = UUID.randomUUID();
        UUID evidence = UUID.randomUUID();
        when(service.analyze(adoption, evidence)).thenThrow(new SuggestionNotFoundException("Preuve", evidence));
        mockMvc.perform(post(BASE + "/analyze").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"adoptionId\":\"" + adoption + "\",\"evidenceId\":\"" + evidence + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Evidence Suggestion Not Found"));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void le_manager_qualite_accepte() throws Exception {
        when(service.accept(ID)).thenReturn(view(SuggestionStatus.ACCEPTED));
        mockMvc.perform(post(BASE + "/" + ID + "/accept").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
    }

    @Test
    @WithMockUser(roles = "DIRECTOR_QUALITY")
    void la_direction_qualite_accepte_comme_partielle() throws Exception {
        when(service.acceptAsPartial(ID)).thenReturn(view(SuggestionStatus.ACCEPTED_PARTIAL));
        mockMvc.perform(post(BASE + "/" + ID + "/accept-partial").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED_PARTIAL"));
    }

    @Test
    @WithMockUser(roles = "ADMIN_TENANT")
    void un_refus_porte_son_motif() throws Exception {
        when(service.refuse(eq(ID), eq(RefusalReason.OUT_OF_SCOPE))).thenReturn(view(SuggestionStatus.REFUSED));
        mockMvc.perform(post(BASE + "/" + ID + "/refuse").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"OUT_OF_SCOPE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUSED"));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void un_refus_sans_motif_est_refuse() throws Exception {
        mockMvc.perform(post(BASE + "/" + ID + "/refuse").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verify(service, never()).refuse(any(), any());
    }

    @Test
    @WithMockUser(roles = "USER")
    void un_simple_utilisateur_ne_decide_pas() throws Exception {
        mockMvc.perform(post(BASE + "/" + ID + "/accept").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/" + ID + "/accept-partial").with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/" + ID + "/refuse").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"OTHER\"}")).andExpect(status().isForbidden());
        verify(service, never()).accept(any());
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void une_decision_deja_prise_repond_409() throws Exception {
        when(service.accept(ID)).thenThrow(new SuggestionStateException("déjà décidée"));
        mockMvc.perform(post(BASE + "/" + ID + "/accept").with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("déjà décidée"));
    }
}
