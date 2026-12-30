package com.openlab.qualitos.quality.standards.suggestion.web;

import com.openlab.qualitos.quality.aigateway.AiGatewayException;
import com.openlab.qualitos.quality.common.MethodSecurityTestConfig;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.Requirement;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService.Origin;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService.SharedClause;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService.SharedClauses;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService.Target;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("web")
@WebMvcTest(controllers = SharedClauseController.class)
@Import({MethodSecurityTestConfig.class, EvidenceSuggestionExceptionHandler.class})
class SharedClauseControllerTest {

    static final UUID ADOPTION = UUID.randomUUID();
    static final UUID OTHER = UUID.randomUUID();
    static final UUID REQUIREMENT = UUID.randomUUID();
    static final String URL = "/api/v1/standards/shared-clauses";

    @Autowired MockMvc mockMvc;
    @MockitoBean SharedClauseService service;

    static SharedClause shared(Origin origin) {
        return new SharedClause(OTHER, "iso-14001", "ISO 14001", "7.2", "Compétences", origin,
                List.of(new Requirement(REQUIREMENT, "7.2", "Compétences", "Assurer la compétence")));
    }

    static MockHttpServletRequestBuilder search() {
        return get(URL).param("adoptionId", ADOPTION.toString()).param("requirementId", REQUIREMENT.toString());
    }

    static MockHttpServletRequestBuilder send(String path, String body) {
        return post(URL + path).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    static String compareBody(int others) {
        return "{\"adoptionId\":\"" + ADOPTION + "\",\"requirementId\":\"" + REQUIREMENT + "\",\"otherAdoptionIds\":["
                + IntStream.range(0, others).mapToObj(i -> "\"" + OTHER + "\"").collect(Collectors.joining(",")) + "]}";
    }

    @Test
    @WithMockUser
    void la_recherche_rend_les_equivalences_et_les_normes_a_comparer() throws Exception {
        when(service.find(ADOPTION, REQUIREMENT))
                .thenReturn(new SharedClauses(List.of(shared(Origin.CATALOGUE)), List.of(OTHER)));

        mockMvc.perform(search()).andExpect(status().isOk())
                .andExpect(jsonPath("$.shared[0].origin").value("CATALOGUE"))
                .andExpect(jsonPath("$.shared[0].requirements[0].id").value(REQUIREMENT.toString()))
                .andExpect(jsonPath("$.toCompare[0]").value(OTHER.toString()));
    }

    @Test
    @WithMockUser
    void la_comparaison_est_bornee_et_une_panne_de_l_IA_se_dit() throws Exception {
        when(service.compare(ADOPTION, REQUIREMENT, List.of(OTHER))).thenReturn(List.of(shared(Origin.CLOSE_BY_AI)));

        mockMvc.perform(send("/compare", compareBody(1))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].origin").value("CLOSE_BY_AI"));
        mockMvc.perform(send("/compare", compareBody(0))).andExpect(status().isBadRequest());
        mockMvc.perform(send("/compare", compareBody(6))).andExpect(status().isBadRequest());

        when(service.compare(any(), any(), any())).thenThrow(new AiGatewayException("panne"));
        mockMvc.perform(send("/compare", compareBody(1))).andExpect(status().isBadGateway());
    }

    @Test
    @WithMockUser
    void la_piece_se_lie_aux_exigences_choisies() throws Exception {
        when(service.link(OTHER, "Note", List.of(new Target(ADOPTION, List.of(REQUIREMENT))))).thenReturn(1);

        mockMvc.perform(send("/evidence", "{\"documentId\":\"" + OTHER + "\",\"note\":\"Note\",\"targets\":[{\"adoptionId\":\""
                        + ADOPTION + "\",\"requirementIds\":[\"" + REQUIREMENT + "\"]}]}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.created").value(1));
        mockMvc.perform(send("/evidence", "{\"documentId\":\"" + OTHER + "\",\"targets\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser
    void une_exigence_inconnue_404() throws Exception {
        when(service.find(any(), any())).thenThrow(new SuggestionNotFoundException("Exigence", REQUIREMENT));
        mockMvc.perform(search()).andExpect(status().isNotFound());
    }

    @Test
    void sans_jeton_rien_ne_se_demande() throws Exception {
        mockMvc.perform(search()).andExpect(status().isUnauthorized());
        mockMvc.perform(send("/compare", compareBody(1))).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
}
