package com.openlab.qualitos.quality.airouting.web;

import com.openlab.qualitos.quality.airouting.application.AiKeyVaultUnavailableException;
import com.openlab.qualitos.quality.airouting.application.AiProviderKeyAdminService;
import com.openlab.qualitos.quality.airouting.application.AiProviderKeyDto;
import com.openlab.qualitos.quality.airouting.domain.AiProvider;
import com.openlab.qualitos.quality.airouting.domain.InvalidAiApiKeyException;
import com.openlab.qualitos.quality.airouting.domain.KeylessAiProviderException;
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
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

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
 * La clé propre du client (ADR 0169) : son administrateur seul la pose, avec un
 * second facteur ; la réponse ne la rend jamais ; le client vient du jeton.
 */
@Tag("web")
@WebMvcTest(controllers = AiProviderKeyController.class)
@Import(MethodSecurityTestConfig.class)
class AiProviderKeyControllerTest {

    private static final String BASE = "/api/v1/ai/provider-keys";
    private static final UUID ADMIN = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String SECRET = "s".repeat(20) + "WXYZ";

    @Autowired MockMvc mockMvc;
    @MockitoBean AiProviderKeyAdminService service;
    @MockitoBean StepUpGuard stepUp;

    private static AiProviderKeyDto.Listing withMistral() {
        return new AiProviderKeyDto.Listing("TENANT", true, List.of(
                new AiProviderKeyDto.KeyView("anthropic", false, null, null, null),
                new AiProviderKeyDto.KeyView("mistral", true, "WXYZ", Instant.parse("2026-12-19T10:00:00Z"), ADMIN)));
    }

    @Test
    @WithMockUser(roles = "ADMIN_TENANT")
    void l_administrateur_lit_pose_et_retire_sa_cle_sans_qu_elle_soit_jamais_rendue() throws Exception {
        when(service.listTenant()).thenReturn(withMistral());
        when(service.setTenant(any())).thenReturn(withMistral());
        when(service.removeTenant("mistral")).thenReturn(new AiProviderKeyDto.Listing("TENANT", true, List.of()));

        mockMvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scope").value("TENANT"))
                .andExpect(jsonPath("$.vaultAvailable").value(true))
                .andExpect(jsonPath("$.keys[1].lastFour").value("WXYZ"))
                .andExpect(jsonPath("$.keys[1].apiKey").doesNotExist());
        mockMvc.perform(put(BASE + "/mistral").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"apiKey\":\"" + SECRET + "\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(SECRET))));
        mockMvc.perform(delete(BASE + "/mistral").with(csrf()))
                .andExpect(status().isOk());

        verify(service).setTenant(argThat(c -> "mistral".equals(c.provider()) && SECRET.equals(c.apiKey())));
        verify(stepUp).require("enregistrer une clé de fournisseur d'IA");
        verify(stepUp).require("retirer une clé de fournisseur d'IA");
    }

    @Test
    @WithMockUser(roles = "ADMIN_TENANT")
    void sans_second_facteur_rien_n_est_ecrit_ni_retire() throws Exception {
        doThrow(new StepUpRequiredException("enregistrer une clé de fournisseur d'IA")).when(stepUp).require(any());

        mockMvc.perform(put(BASE + "/mistral").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"apiKey\":\"" + SECRET + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/step-up-required"));
        mockMvc.perform(delete(BASE + "/mistral").with(csrf()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"USER", "QUALITY_MANAGER", "QUALITY_DIRECTOR", "AUDITOR"})
    void les_autres_profils_ne_lisent_ni_ne_changent_rien(String role) throws Exception {
        mockMvc.perform(get(BASE).with(user("u").roles(role))).andExpect(status().isForbidden());
        mockMvc.perform(put(BASE + "/mistral").with(csrf()).with(user("u").roles(role))
                .contentType(MediaType.APPLICATION_JSON).content("{\"apiKey\":\"" + SECRET + "\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(BASE + "/mistral").with(csrf()).with(user("u").roles(role)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithAnonymousUser
    void un_anonyme_n_obtient_rien() throws Exception {
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "ADMIN_TENANT")
    void le_corps_ne_porte_que_la_cle_et_le_client_ne_s_y_glisse_pas() throws Exception {
        when(service.setTenant(any())).thenReturn(withMistral());

        mockMvc.perform(put(BASE + "/mistral").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"apiKey\":\"" + SECRET + "\",\"tenantId\":\"99999999-9999-9999-9999-999999999999\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(put(BASE + "/mistral").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        verify(service).setTenant(argThat(c -> SECRET.equals(c.apiKey())));
    }

    @Test
    @WithMockUser(roles = "ADMIN_TENANT")
    void une_cle_refusee_rend_400_sans_la_citer() throws Exception {
        when(service.setTenant(any())).thenThrow(new InvalidAiApiKeyException());

        mockMvc.perform(put(BASE + "/mistral").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"apiKey\":\"pas-une-cle\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/ai-api-key-invalid"))
                .andExpect(content().string(not(containsString("pas-une-cle"))));
    }

    @Test
    @WithMockUser(roles = "ADMIN_TENANT")
    void le_modele_local_rend_400_et_un_coffre_absent_503() throws Exception {
        when(service.removeTenant("ollama")).thenThrow(new KeylessAiProviderException(AiProvider.OLLAMA));
        when(service.setTenant(any())).thenThrow(new AiKeyVaultUnavailableException());

        mockMvc.perform(delete(BASE + "/ollama").with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/ai-provider-keyless"));
        mockMvc.perform(put(BASE + "/mistral").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"apiKey\":\"" + SECRET + "\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/ai-key-vault-unavailable"));
    }

    @Test
    void le_corps_ne_montre_pas_la_cle_dans_une_trace() {
        org.assertj.core.api.Assertions.assertThat(new AiProviderKeyWebDto(SECRET).toString())
                .doesNotContain(SECRET);
    }
}
