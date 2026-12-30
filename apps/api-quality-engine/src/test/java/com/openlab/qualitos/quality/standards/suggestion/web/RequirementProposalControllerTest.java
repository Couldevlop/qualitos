package com.openlab.qualitos.quality.standards.suggestion.web;

import com.openlab.qualitos.quality.aigateway.AiGatewayException;
import com.openlab.qualitos.quality.common.MethodSecurityTestConfig;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.Requirement;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalService;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalService.Outcome;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalService.Proposal;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("web")
@WebMvcTest(controllers = RequirementProposalController.class)
@Import({MethodSecurityTestConfig.class, EvidenceSuggestionExceptionHandler.class})
class RequirementProposalControllerTest {

    static final UUID ADOPTION = UUID.randomUUID();
    static final UUID DOCUMENT = UUID.randomUUID();
    static final String URL = "/api/v1/standards/requirement-proposals";
    static final String FILE_URL = "/api/v1/document-files/standards-evidence/" + ADOPTION + "/requirement-proposals";
    static final MockMultipartFile PDF = new MockMultipartFile("file", "PV.pdf", "application/pdf", new byte[]{1, 2});

    @Autowired MockMvc mockMvc;
    @MockitoBean RequirementProposalService service;

    static Proposal proposal() {
        return new Proposal(Outcome.PROPOSED, "PV",
                List.of(new Requirement(DOCUMENT, "8.5.2", "Production", "Identifier")), List.of(DOCUMENT));
    }

    static String body() {
        return "{\"adoptionId\":\"" + ADOPTION + "\",\"documentId\":\"" + DOCUMENT + "\"}";
    }

    @Test
    @WithMockUser
    void tout_utilisateur_demande_les_exigences_proches_d_un_document() throws Exception {
        when(service.forDocument(ADOPTION, DOCUMENT)).thenReturn(proposal());

        mockMvc.perform(post(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("PROPOSED"))
                .andExpect(jsonPath("$.requirements[0].code").value("8.5.2"))
                .andExpect(jsonPath("$.citedIds[0]").value(DOCUMENT.toString()));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void un_fichier_se_soumet_sans_etre_depose() throws Exception {
        when(service.forFile(ADOPTION, "PV.pdf", "application/pdf", new byte[]{1, 2})).thenReturn(proposal());

        mockMvc.perform(multipart(FILE_URL).file(PDF).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentTitle").value("PV"));
    }

    @Test
    @WithMockUser
    void document_absent_400_adoption_inconnue_404_IA_en_panne_502() throws Exception {
        mockMvc.perform(post(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"adoptionId\":\"" + ADOPTION + "\"}")).andExpect(status().isBadRequest());

        when(service.forDocument(any(), any())).thenThrow(new SuggestionNotFoundException("Adoption", ADOPTION));
        mockMvc.perform(post(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isNotFound());

        org.mockito.Mockito.reset(service);
        when(service.forDocument(any(), any())).thenThrow(new AiGatewayException("panne"));
        mockMvc.perform(post(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isBadGateway());
    }

    @Test
    void sans_jeton_rien_ne_se_demande() throws Exception {
        mockMvc.perform(post(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
}
