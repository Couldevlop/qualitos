package com.openlab.qualitos.quality.offboarding.web;

import com.openlab.qualitos.quality.common.MethodSecurityTestConfig;
import com.openlab.qualitos.quality.common.StepUpGuard;
import com.openlab.qualitos.quality.common.StepUpProperties;
import com.openlab.qualitos.quality.offboarding.application.OffboardingService;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingJob;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingStateException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La surface plateforme de fin de contrat : réservée à l'éditeur, et les actes
 * qui sortent ou détruisent des données exigent le second facteur — prouvé
 * avec le vrai {@link StepUpGuard}, pas un double.
 */
@Tag("web")
@WebMvcTest(controllers = PlatformOffboardingController.class)
@Import({MethodSecurityTestConfig.class, StepUpGuard.class, StepUpProperties.class})
class PlatformOffboardingControllerTest {

    private static final UUID CLIENT = UUID.randomUUID();
    private static final String BASE = "/api/v1/platform/offboarding/" + CLIENT;

    @Autowired MockMvc mockMvc;
    @MockitoBean OffboardingService service;

    private static RequestPostProcessor superAdminWithSecondFactor() {
        return jwt().jwt(t -> t.subject("editeur").claim("acr", "gold"))
                .authorities(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"));
    }

    private static RequestPostProcessor superAdminWithoutSecondFactor() {
        return jwt().jwt(t -> t.subject("editeur")).authorities(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"));
    }

    private static RequestPostProcessor tenantAdmin() {
        return jwt().jwt(t -> t.claim("acr", "gold")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN_TENANT"));
    }

    private static OffboardingJob running(OffboardingJob.Kind kind) {
        return OffboardingJob.start(UUID.randomUUID(), CLIENT, kind, "editeur", Instant.parse("2026-12-15T09:00:00Z"));
    }

    // ---------- rôle ----------

    @Test
    void a_tenant_admin_reaches_none_of_the_endpoints() throws Exception {
        mockMvc.perform(post(BASE + "/export").with(tenantAdmin()).with(csrf())
                .contentType("application/zip").content(new byte[] {1})).andExpect(status().isForbidden());
        mockMvc.perform(get(BASE + "/export").with(tenantAdmin())).andExpect(status().isForbidden());
        mockMvc.perform(get(BASE + "/export/link").with(tenantAdmin())).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/purge").with(tenantAdmin()).with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(get(BASE + "/purge").with(tenantAdmin())).andExpect(status().isForbidden());
        mockMvc.perform(post(BASE + "/certificate-seal").with(tenantAdmin()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"sha256\":\"x\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    // ---------- second facteur ----------

    @Test
    void without_second_factor_nothing_leaves_or_is_destroyed() throws Exception {
        mockMvc.perform(post(BASE + "/export").with(superAdminWithoutSecondFactor()).with(csrf())
                        .contentType("application/zip").content(new byte[] {1}))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/step-up-required"));
        mockMvc.perform(get(BASE + "/export/link").with(superAdminWithoutSecondFactor()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/step-up-required"));
        mockMvc.perform(post(BASE + "/purge").with(superAdminWithoutSecondFactor()).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/step-up-required"));
        mockMvc.perform(post(BASE + "/certificate-seal").with(superAdminWithoutSecondFactor()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"sha256\":\"" + "a".repeat(64) + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/step-up-required"));
        verifyNoInteractions(service);
    }

    // ---------- chemins nominaux ----------

    @Test
    void the_export_starts_from_the_zip_body() throws Exception {
        when(service.startExport(eq(CLIENT), any())).thenReturn(running(OffboardingJob.Kind.EXPORT));

        mockMvc.perform(post(BASE + "/export").with(superAdminWithSecondFactor()).with(csrf())
                        .contentType("application/zip").content(new byte[] {80, 75}))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.kind").value("EXPORT"))
                .andExpect(jsonPath("$.status").value("RUNNING"))
                .andExpect(jsonPath("$.tenantId").value(CLIENT.toString()));
    }

    @Test
    void job_states_are_read_or_answered_404() throws Exception {
        when(service.latest(CLIENT, OffboardingJob.Kind.EXPORT)).thenReturn(Optional.of(running(OffboardingJob.Kind.EXPORT)));
        when(service.latest(CLIENT, OffboardingJob.Kind.PURGE)).thenReturn(Optional.empty());

        mockMvc.perform(get(BASE + "/export").with(superAdminWithoutSecondFactor()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RUNNING"));
        mockMvc.perform(get(BASE + "/purge").with(superAdminWithoutSecondFactor()))
                .andExpect(status().isNotFound());

        when(service.latest(CLIENT, OffboardingJob.Kind.EXPORT)).thenReturn(Optional.empty());
        when(service.latest(CLIENT, OffboardingJob.Kind.PURGE)).thenReturn(Optional.of(running(OffboardingJob.Kind.PURGE)));
        mockMvc.perform(get(BASE + "/export").with(superAdminWithoutSecondFactor()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(BASE + "/purge").with(superAdminWithoutSecondFactor()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.kind").value("PURGE"));
    }

    @Test
    void the_download_link_is_returned() throws Exception {
        when(service.exportLink(CLIENT)).thenReturn(new OffboardingService.ArchiveLinkView("https://s3/x",
                Instant.parse("2026-12-15T09:15:00Z")));

        mockMvc.perform(get(BASE + "/export/link").with(superAdminWithSecondFactor()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.url").value("https://s3/x"));
    }

    @Test
    void the_purge_starts_with_the_second_factor() throws Exception {
        when(service.startPurge(CLIENT)).thenReturn(running(OffboardingJob.Kind.PURGE));

        mockMvc.perform(post(BASE + "/purge").with(superAdminWithSecondFactor()).with(csrf()))
                .andExpect(status().isAccepted()).andExpect(jsonPath("$.kind").value("PURGE"));
    }

    @Test
    void the_certificate_is_sealed() throws Exception {
        String sha = "a".repeat(64);
        when(service.sealCertificate(CLIENT, sha)).thenReturn(new OffboardingService.CertificateSeal("env", "r-1",
                Instant.parse("2026-12-15T09:00:00Z")));

        mockMvc.perform(post(BASE + "/certificate-seal").with(superAdminWithSecondFactor()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"sha256\":\"" + sha + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.signatureEnvelope").value("env"))
                .andExpect(jsonPath("$.anchorRef").value("r-1"));
    }

    // ---------- refus ----------

    @Test
    void a_state_conflict_is_a_409_problem() throws Exception {
        when(service.startPurge(CLIENT)).thenThrow(new OffboardingStateException("aucun export abouti"));

        mockMvc.perform(post(BASE + "/purge").with(superAdminWithSecondFactor()).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/offboarding-state"))
                .andExpect(jsonPath("$.detail").value("aucun export abouti"));
    }

    @Test
    void an_invalid_request_is_a_400_problem() throws Exception {
        when(service.sealCertificate(eq(CLIENT), any())).thenThrow(new IllegalArgumentException("empreinte invalide"));

        mockMvc.perform(post(BASE + "/certificate-seal").with(superAdminWithSecondFactor()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"sha256\":\"zz\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("empreinte invalide"));
    }
}
