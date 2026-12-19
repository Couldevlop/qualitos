package com.openlab.qualitos.quality.airouting.web;

import com.openlab.qualitos.quality.airouting.application.AiProviderKeyAdminService;
import com.openlab.qualitos.quality.airouting.application.AiProviderKeyDto;
import com.openlab.qualitos.quality.common.MethodSecurityTestConfig;
import com.openlab.qualitos.quality.common.StepUpGuard;
import com.openlab.qualitos.quality.common.StepUpRequiredException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La clé de plateforme (ADR 0169) : le super-administrateur seul, avec un second
 * facteur. Un administrateur de client n'y touche pas — il choisirait sinon le
 * compte sous lequel partent les demandes de tous les autres.
 */
@Tag("web")
@WebMvcTest(controllers = PlatformAiProviderKeyController.class)
@Import(MethodSecurityTestConfig.class)
class PlatformAiProviderKeyControllerTest {

    private static final String BASE = "/api/v1/platform/ai/provider-keys";
    private static final String SECRET = "s".repeat(20) + "WXYZ";

    @Autowired MockMvc mockMvc;
    @MockitoBean AiProviderKeyAdminService service;
    @MockitoBean StepUpGuard stepUp;

    private static AiProviderKeyDto.Listing listing() {
        return new AiProviderKeyDto.Listing("PLATFORM", true, List.of(
                new AiProviderKeyDto.KeyView("anthropic", true, "WXYZ", null, null),
                new AiProviderKeyDto.KeyView("mistral", false, null, null, null)));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void le_super_administrateur_lit_pose_et_retire_la_cle_de_plateforme() throws Exception {
        when(service.listPlatform()).thenReturn(listing());
        when(service.setPlatform(any())).thenReturn(listing());
        when(service.removePlatform("anthropic")).thenReturn(listing());

        mockMvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("PLATFORM"))
                .andExpect(jsonPath("$.keys[0].configured").value(true));
        mockMvc.perform(put(BASE + "/anthropic").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"apiKey\":\"" + SECRET + "\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(SECRET))));
        mockMvc.perform(delete(BASE + "/anthropic").with(csrf())).andExpect(status().isOk());

        verify(service).setPlatform(argThat(c -> "anthropic".equals(c.provider()) && SECRET.equals(c.apiKey())));
        verify(stepUp).require("enregistrer une clé de fournisseur d'IA de la plateforme");
        verify(stepUp).require("retirer une clé de fournisseur d'IA de la plateforme");
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void sans_second_facteur_la_cle_de_plateforme_ne_change_pas() throws Exception {
        doThrow(new StepUpRequiredException("x")).when(stepUp).require(any());

        mockMvc.perform(put(BASE + "/anthropic").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"apiKey\":\"" + SECRET + "\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(BASE + "/anthropic").with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN_TENANT", "ADMIN", "QUALITY_DIRECTOR", "USER"})
    void aucun_autre_profil_n_atteint_la_cle_de_plateforme(String role) throws Exception {
        mockMvc.perform(get(BASE).with(user("u").roles(role))).andExpect(status().isForbidden());
        mockMvc.perform(put(BASE + "/mistral").with(csrf()).with(user("u").roles(role))
                .contentType(MediaType.APPLICATION_JSON).content("{\"apiKey\":\"" + SECRET + "\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(BASE + "/mistral").with(csrf()).with(user("u").roles(role)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
}
