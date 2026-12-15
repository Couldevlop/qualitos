package com.openlab.qualitos.core.offboarding.web;

import com.openlab.qualitos.core.common.GlobalExceptionHandler;
import com.openlab.qualitos.core.config.SecurityConfig;
import com.openlab.qualitos.core.offboarding.application.OffboardingNotFoundException;
import com.openlab.qualitos.core.offboarding.application.OffboardingPorts;
import com.openlab.qualitos.core.offboarding.application.OffboardingService;
import com.openlab.qualitos.core.offboarding.application.RemoteServiceException;
import com.openlab.qualitos.core.offboarding.application.SecondFactorRequiredException;
import com.openlab.qualitos.core.offboarding.domain.ArchiveFacts;
import com.openlab.qualitos.core.offboarding.domain.ErasureCertificate;
import com.openlab.qualitos.core.offboarding.domain.Offboarding;
import com.openlab.qualitos.core.offboarding.domain.OffboardingStateException;
import com.openlab.qualitos.core.offboarding.domain.PurgeTooEarlyException;
import com.openlab.qualitos.core.offboarding.domain.StepReport;
import com.openlab.qualitos.core.offboarding.domain.TenantNameMismatchException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OffboardingController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class OffboardingControllerTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");
    private static final String BASE = "/api/v1/tenants/" + TENANT + "/offboarding";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private OffboardingService service;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static Offboarding purging() {
        return Offboarding.restore(UUID.randomUUID(), TENANT, "Acme", "acme", Offboarding.Status.PURGING, T0,
                UUID.randomUUID(), T0, T0.plusSeconds(86400 * 30), null, new ArchiveFacts("a", 5, 2, "m"), T0,
                UUID.randomUUID(), Map.of(Offboarding.Step.CORE, new StepReport(Map.of("x", 2L, "y", 3L), null, T0)),
                null, null);
    }

    private static List<MockHttpServletRequestBuilder> everyRoute() {
        return List.of(get(BASE), post(BASE + "/export").with(csrf()), post(BASE + "/sync").with(csrf()),
                get(BASE + "/export/link"),
                post(BASE + "/purge").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantName\":\"Acme\"}"),
                get(BASE + "/certificate"));
    }

    @Test
    @WithMockUser(roles = "ADMIN_TENANT")
    void a_tenant_admin_is_refused_everywhere() throws Exception {
        for (MockHttpServletRequestBuilder route : everyRoute()) {
            mvc.perform(route).andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);
    }

    @Test
    void an_anonymous_caller_is_refused_everywhere() throws Exception {
        for (MockHttpServletRequestBuilder route : everyRoute()) {
            mvc.perform(route).andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void the_view_shows_the_four_steps_and_the_archive() throws Exception {
        when(service.find(TENANT)).thenReturn(Optional.of(purging()));
        mvc.perform(get(BASE)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PURGING"))
                .andExpect(jsonPath("$.tenantName").value("Acme"))
                .andExpect(jsonPath("$.archive.fileCount").value(2))
                .andExpect(jsonPath("$.steps.length()").value(4))
                .andExpect(jsonPath("$.steps[3].step").value("CORE"))
                .andExpect(jsonPath("$.steps[3].done").value(true))
                .andExpect(jsonPath("$.steps[3].rows").value(5))
                .andExpect(jsonPath("$.steps[3].items").value(2))
                .andExpect(jsonPath("$.steps[0].done").value(false))
                .andExpect(jsonPath("$.certificateAvailable").value(false));
        when(service.find(TENANT)).thenReturn(Optional.empty());
        mvc.perform(get(BASE)).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void export_sync_link_purge_and_certificate_answer() throws Exception {
        Offboarding exporting = Offboarding.requestExport(UUID.randomUUID(), TENANT, "Acme", "acme", null,
                java.time.Clock.systemUTC());
        when(service.startExport(TENANT)).thenReturn(exporting);
        when(service.sync(TENANT)).thenReturn(exporting);
        when(service.exportLink(TENANT)).thenReturn(new OffboardingPorts.DownloadLink("https://dl", T0));
        when(service.startPurge(TENANT, "Acme")).thenReturn(purging());
        when(service.certificate(TENANT)).thenReturn(new ErasureCertificate(new byte[] {'%', 'P'}, "s".repeat(64),
                "{}", "ref", T0));

        mvc.perform(post(BASE + "/export").with(csrf())).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("EXPORTING"))
                .andExpect(jsonPath("$.archive").doesNotExist());
        mvc.perform(post(BASE + "/sync").with(csrf())).andExpect(status().isOk());
        mvc.perform(get(BASE + "/export/link")).andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://dl"));
        mvc.perform(post(BASE + "/purge").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tenantName\":\"Acme\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PURGING"));
        mvc.perform(get(BASE + "/certificate")).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("X-Certificate-Sha256", "s".repeat(64)));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void the_refusals_carry_a_type_the_console_recognises() throws Exception {
        when(service.startPurge(any(), any()))
                .thenThrow(new SecondFactorRequiredException())
                .thenThrow(new PurgeTooEarlyException(T0))
                .thenThrow(new TenantNameMismatchException())
                .thenThrow(new OffboardingStateException("etat"))
                .thenThrow(new OffboardingNotFoundException("absent"))
                .thenThrow(new RemoteServiceException("moteur"));
        String[][] expected = {
                {"403", "step-up-required"}, {"409", "offboarding-too-early"}, {"422", "offboarding-name-mismatch"},
                {"409", "offboarding-state"}, {"404", "offboarding-not-found"}, {"502", "offboarding-remote"}};
        for (String[] e : expected) {
            mvc.perform(post(BASE + "/purge").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"tenantName\":\"x\"}"))
                    .andExpect(status().is(Integer.parseInt(e[0])))
                    .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/" + e[1]));
        }
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void a_purge_without_body_reaches_the_service_with_no_name() throws Exception {
        when(service.startPurge(TENANT, null)).thenThrow(new TenantNameMismatchException());
        mvc.perform(post(BASE + "/purge").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity());
    }
}
