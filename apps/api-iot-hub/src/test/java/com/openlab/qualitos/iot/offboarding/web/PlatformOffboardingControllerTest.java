package com.openlab.qualitos.iot.offboarding.web;

import com.openlab.qualitos.iot.infrastructure.config.SecurityConfig;
import com.openlab.qualitos.iot.offboarding.application.IotOffboardingService;
import com.openlab.qualitos.iot.offboarding.application.OffboardingFailedException;
import com.openlab.qualitos.iot.offboarding.domain.PurgeResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = PlatformOffboardingController.class)
@Import({SecurityConfig.class, OffboardingExceptionHandler.class, StepUpGuard.class, StepUpProperties.class})
@ActiveProfiles("test")
// Paliers restreints à dessein : prouve que la configuration est bien lue.
@TestPropertySource(properties = "qualitos.security.step-up.accepted-acr=gold,mfa")
@Tag("web")
class PlatformOffboardingControllerTest {

    private static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String BASE = "/api/v1/platform/offboarding/" + TENANT;

    @Autowired private MockMvc mvc;
    @MockitoBean private IotOffboardingService service;

    private static SimpleGrantedAuthority role(String name) {
        return new SimpleGrantedAuthority("ROLE_" + name);
    }

    /** L'éditeur entré avec son code à usage unique (palier {@code gold}). */
    private static RequestPostProcessor superAdminWithSecondFactor() {
        return jwt().jwt(b -> b.claim("acr", "gold")).authorities(role("SUPER_ADMIN"));
    }

    /** L'éditeur entré par mot de passe seul (palier {@code silver}). */
    private static RequestPostProcessor superAdminWithoutSecondFactor() {
        return jwt().jwt(b -> b.claim("acr", "silver").claim("amr", List.of("pwd")))
                .authorities(role("SUPER_ADMIN"));
    }

    @Test
    void unauthenticated_calls_are_rejected() throws Exception {
        mvc.perform(post(BASE + "/purge")).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE + "/export")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void a_tenant_admin_cannot_purge_or_export_even_its_own_tenant() throws Exception {
        mvc.perform(post(BASE + "/purge")
                        .with(jwt().jwt(b -> b.claim("tenant_id", TENANT.toString()))
                                .authorities(role("ADMIN_TENANT"))))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/export")
                        .with(jwt().jwt(b -> b.claim("tenant_id", TENANT.toString()))
                                .authorities(role("ADMIN_TENANT"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void the_super_admin_purges_the_tenant_named_by_the_path() throws Exception {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("iot_telemetry", 12L);
        counts.put("iot_devices", 3L);
        when(service.purge(TENANT)).thenReturn(new PurgeResult(counts, true));

        mvc.perform(post(BASE + "/purge").with(superAdminWithSecondFactor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedRows.iot_telemetry").value(12))
                .andExpect(jsonPath("$.deletedRows.iot_devices").value(3))
                .andExpect(jsonPath("$.aggregateRefreshed").value(true));
    }

    @Test
    void a_failed_purge_answers_500_and_never_looks_like_success() throws Exception {
        when(service.purge(TENANT)).thenThrow(new OffboardingFailedException("effacement annulé", new RuntimeException()));

        mvc.perform(post(BASE + "/purge").with(superAdminWithSecondFactor()))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/offboarding-failed"));
    }

    @Test
    void the_super_admin_streams_the_export_as_a_zip() throws Exception {
        doAnswer(inv -> {
            OutputStream out = inv.getArgument(1);
            out.write("PK".getBytes(StandardCharsets.US_ASCII));
            return null;
        }).when(service).export(eq(TENANT), any(OutputStream.class));

        MvcResult started = mvc.perform(get(BASE + "/export").with(superAdminWithSecondFactor()))
                .andExpect(request().asyncStarted())
                .andReturn();

        mvc.perform(asyncDispatch(started))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/zip"))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"iot-hub-" + TENANT + ".zip\""))
                .andExpect(content().string("PK"));
    }

    @Test
    void the_super_admin_without_second_factor_cannot_purge() throws Exception {
        mvc.perform(post(BASE + "/purge").with(superAdminWithoutSecondFactor()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/step-up-required"))
                .andExpect(jsonPath("$.title").value("Second Factor Required"))
                .andExpect(jsonPath("$.action").value("effacer les données d'un client"))
                .andExpect(jsonPath("$.timestamp").exists());
        verifyNoInteractions(service);
    }

    @Test
    void the_super_admin_without_second_factor_cannot_export() throws Exception {
        mvc.perform(get(BASE + "/export").with(superAdminWithoutSecondFactor()))
                .andExpect(request().asyncNotStarted())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/step-up-required"))
                .andExpect(jsonPath("$.action").value("exporter les données d'un client"));
        verifyNoInteractions(service);
    }

    @Test
    void the_second_factor_may_be_proven_by_amr_alone() throws Exception {
        when(service.purge(TENANT)).thenReturn(new PurgeResult(Map.of(), true));

        mvc.perform(post(BASE + "/purge")
                        .with(jwt().jwt(b -> b.claim("amr", List.of("pwd", "otp"))).authorities(role("SUPER_ADMIN"))))
                .andExpect(status().isOk());
    }

    @Test
    void a_level_the_configuration_does_not_accept_is_refused() throws Exception {
        // « 2 » vaut second facteur par défaut, mais la configuration de ce banc ne l'accepte pas.
        mvc.perform(post(BASE + "/purge")
                        .with(jwt().jwt(b -> b.claim("acr", "2")).authorities(role("SUPER_ADMIN"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
}
