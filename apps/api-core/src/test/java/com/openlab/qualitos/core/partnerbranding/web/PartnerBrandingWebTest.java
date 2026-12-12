package com.openlab.qualitos.core.partnerbranding.web;

import com.openlab.qualitos.core.config.SecurityConfig;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.ReportBrandingRefusedException;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.ReportBrandingUnavailableException;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingService;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.BrandView;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.CoBrandingView;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.ConsentView;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingViews.ReportBrandingView;
import com.openlab.qualitos.core.partnerbranding.application.ReportCoBrandingService;
import com.openlab.qualitos.core.partnerbranding.domain.CoBrandingConflictException;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrandingNotFoundException;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrandingRejectedException;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerLogo;
import com.openlab.qualitos.core.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Les trois surfaces de la marque des cabinets (ADR 0160), vues de l'extérieur. */
@WebMvcTest({PartnerFirmBrandingController.class, ReportCoBrandingConsentController.class,
        DelegatedReportBrandingController.class})
@Import({SecurityConfig.class, PartnerBrandingExceptionHandler.class})
@DisplayName("Marque des cabinets — web")
class PartnerBrandingWebTest {

    static final UUID CLIENT = UUID.fromString("00000000-0000-0000-0000-00000000c001");
    static final UUID CABINET = UUID.fromString("00000000-0000-0000-0000-00000000f001");
    static final UUID ACCORD = UUID.fromString("00000000-0000-0000-0000-00000000e001");
    static final String ADMIN = "00000000-0000-0000-0000-00000000a001";
    static final String CONSULTANT = "00000000-0000-0000-0000-00000000b001";
    static final Instant NOW = Instant.parse("2026-12-12T09:00:00Z");
    static final byte[] PNG = Arrays.copyOf(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}, 32);

    @Autowired MockMvc mvc;
    @MockitoBean PartnerBrandingService brandings;
    @MockitoBean ReportCoBrandingService reports;
    @MockitoBean JwtDecoder jwtDecoder;

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Nested
    @DisplayName("la console de l'éditeur")
    class Console {

        @Test
        @WithMockUser(roles = "SUPER_ADMIN")
        @DisplayName("lit la marque d'un cabinet")
        void lit() throws Exception {
            given(brandings.view(CABINET)).willReturn(new BrandView(CABINET, "#1A3D7C", true, "a".repeat(64)));
            mvc.perform(get("/api/v1/partner-firms/{id}/branding", CABINET))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.brandColor").value("#1A3D7C"))
                    .andExpect(jsonPath("$.logoAvailable").value(true));
        }

        @Test
        @WithMockUser(roles = "SUPER_ADMIN")
        @DisplayName("pose une couleur ; une couleur refusée rend 400 avec la raison")
        void couleur() throws Exception {
            given(brandings.recolor(CABINET, "#1a3d7c")).willReturn(new BrandView(CABINET, "#1A3D7C", false, null));
            mvc.perform(put("/api/v1/partner-firms/{id}/branding", CABINET).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"brandColor\":\"#1a3d7c\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.brandColor").value("#1A3D7C"));

            given(brandings.recolor(CABINET, "#FAFAFA")).willThrow(new PartnerBrandingRejectedException(
                    PartnerBrandingRejectedException.Reason.COLOR, "contraste insuffisant"));
            mvc.perform(put("/api/v1/partner-firms/{id}/branding", CABINET).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"brandColor\":\"#FAFAFA\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.reason").value("COLOR"))
                    .andExpect(jsonPath("$.detail").value("contraste insuffisant"));
        }

        @Test
        @WithMockUser(roles = "SUPER_ADMIN")
        @DisplayName("un cabinet inconnu : 404")
        void inconnu() throws Exception {
            given(brandings.view(CABINET)).willThrow(new PartnerBrandingNotFoundException("Cabinet introuvable."));
            mvc.perform(get("/api/v1/partner-firms/{id}/branding", CABINET)).andExpect(status().isNotFound());
        }

        @Test
        @WithMockUser(roles = "SUPER_ADMIN")
        @DisplayName("dépose et retire le logo")
        void logo() throws Exception {
            given(brandings.replaceLogo(CABINET, "image/png", PNG))
                    .willReturn(new BrandView(CABINET, null, true, "b".repeat(64)));
            mvc.perform(multipart("/api/v1/partner-firms/{id}/branding/logo", CABINET)
                            .file(new MockMultipartFile("file", "logo.png", "image/png", PNG)).with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.logoAvailable").value(true));

            given(brandings.removeLogo(CABINET)).willReturn(new BrandView(CABINET, null, false, null));
            mvc.perform(delete("/api/v1/partner-firms/{id}/branding/logo", CABINET).with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.logoAvailable").value(false));
        }

        @Test
        @WithMockUser(roles = "SUPER_ADMIN")
        @DisplayName("sert le logo avec son type validé et les en-têtes de prudence ; 304 sur ETag ; 404 sans logo")
        void sert() throws Exception {
            PartnerLogo logo = PartnerLogo.upload("image/png", PNG);
            given(brandings.logo(CABINET)).willReturn(Optional.of(logo));
            mvc.perform(get("/api/v1/partner-firms/{id}/branding/logo", CABINET))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("image/png"))
                    .andExpect(content().bytes(PNG))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("Content-Security-Policy", "default-src 'none'; sandbox"));
            mvc.perform(get("/api/v1/partner-firms/{id}/branding/logo", CABINET)
                            .header(HttpHeaders.IF_NONE_MATCH, "\"" + logo.sha256() + "\""))
                    .andExpect(status().isNotModified());

            given(brandings.logo(CABINET)).willReturn(Optional.empty());
            mvc.perform(get("/api/v1/partner-firms/{id}/branding/logo", CABINET)).andExpect(status().isNotFound());
        }

        @Test
        @WithMockUser(roles = "ADMIN_TENANT")
        @DisplayName("un administrateur de client ne touche pas à la marque d'un cabinet")
        void pasEditeur() throws Exception {
            mvc.perform(put("/api/v1/partner-firms/{id}/branding", CABINET).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"brandColor\":\"#1A3D7C\"}"))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/partner-firms/{id}/branding/logo", CABINET)).andExpect(status().isForbidden());
            verifyNoInteractions(brandings);
        }
    }

    @Nested
    @DisplayName("l'administrateur du client")
    class Client {

        @Test
        @WithMockUser(username = ADMIN, roles = "ADMIN_TENANT")
        @DisplayName("lit et décide, accord par accord")
        void decide() throws Exception {
            TenantContext.setTenantId(CLIENT.toString());
            given(reports.consents()).willReturn(List.of(new ConsentView(ACCORD, CABINET, false, null, null)));
            mvc.perform(get("/api/v1/partner-access/report-branding"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].engagementId").value(ACCORD.toString()))
                    .andExpect(jsonPath("$[0].allowed").value(false));

            given(reports.decide(ACCORD, true)).willReturn(new ConsentView(ACCORD, CABINET, true,
                    UUID.fromString(ADMIN), NOW));
            mvc.perform(put("/api/v1/partner-access/{id}/report-branding", ACCORD).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"allowed\":true}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.allowed").value(true))
                    .andExpect(jsonPath("$.decidedBy").value(ADMIN));
        }

        @Test
        @WithMockUser(username = ADMIN, roles = "ADMIN_TENANT")
        @DisplayName("l'accord d'un autre client : 404 ; un accord repris : 409")
        void refus() throws Exception {
            given(reports.decide(eq(ACCORD), anyBoolean())).willThrow(new PartnerBrandingNotFoundException("Accord introuvable."));
            mvc.perform(put("/api/v1/partner-access/{id}/report-branding", ACCORD).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"allowed\":true}"))
                    .andExpect(status().isNotFound());

            UUID repris = UUID.randomUUID();
            given(reports.decide(eq(repris), anyBoolean())).willThrow(new CoBrandingConflictException("repris"));
            mvc.perform(put("/api/v1/partner-access/{id}/report-branding", repris).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"allowed\":true}"))
                    .andExpect(status().isConflict());
        }

        @Test
        @WithMockUser(roles = "QUALITY_MANAGER")
        @DisplayName("un membre qui n'administre pas le client ne décide pas")
        void pasAdmin() throws Exception {
            mvc.perform(put("/api/v1/partner-access/{id}/report-branding", ACCORD).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"allowed\":true}"))
                    .andExpect(status().isForbidden());
            verify(reports, never()).decide(any(), anyBoolean());
        }
    }

    @Nested
    @DisplayName("le moteur, en session déléguée")
    class Moteur {

        @Test
        @WithMockUser(username = CONSULTANT, roles = "CONSULTANT")
        @DisplayName("rend la marque due, à partir des deux jetons, sans mise en cache")
        void marque() throws Exception {
            given(reports.forDelegatedReport(UUID.fromString(CONSULTANT), "jeton-delegation"))
                    .willReturn(new ReportBrandingView(new CoBrandingView("Cabinet Alpha", "#1A3D7C",
                            "image/png", "iVBORw0KGgo=")));
            mvc.perform(get("/api/v1/delegation/report-branding").header("X-Qualitos-Delegation", "jeton-delegation"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andExpect(jsonPath("$.coBranding.firmName").value("Cabinet Alpha"))
                    .andExpect(jsonPath("$.coBranding.logoBase64").value("iVBORw0KGgo="));
        }

        @Test
        @WithMockUser(username = CONSULTANT, roles = "CONSULTANT")
        @DisplayName("aucune marque due : 200 avec une marque nulle")
        void aucune() throws Exception {
            given(reports.forDelegatedReport(UUID.fromString(CONSULTANT), "jeton-delegation"))
                    .willReturn(new ReportBrandingView(null));
            mvc.perform(get("/api/v1/delegation/report-branding").header("X-Qualitos-Delegation", "jeton-delegation"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.coBranding").doesNotExist());
        }

        @Test
        @WithMockUser(username = CONSULTANT, roles = "CONSULTANT")
        @DisplayName("une session qui ne vaut plus : 403 ; une délégation indisponible : 503")
        void refus() throws Exception {
            given(reports.forDelegatedReport(UUID.fromString(CONSULTANT), "repris"))
                    .willThrow(new ReportBrandingRefusedException("Accord repris."));
            mvc.perform(get("/api/v1/delegation/report-branding").header("X-Qualitos-Delegation", "repris"))
                    .andExpect(status().isForbidden());
            given(reports.forDelegatedReport(UUID.fromString(CONSULTANT), "cle"))
                    .willThrow(new ReportBrandingUnavailableException("Clé absente."));
            mvc.perform(get("/api/v1/delegation/report-branding").header("X-Qualitos-Delegation", "cle"))
                    .andExpect(status().isServiceUnavailable());
        }

        @Test
        @DisplayName("sans authentification : 401")
        void anonyme() throws Exception {
            mvc.perform(get("/api/v1/delegation/report-branding").header("X-Qualitos-Delegation", "x"))
                    .andExpect(status().isUnauthorized());
            verifyNoInteractions(reports);
        }
    }
}
