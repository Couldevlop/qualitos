package com.openlab.qualitos.quality.supplier;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;

@Tag("web")
@WebMvcTest(controllers = SupplierController.class)
class SupplierControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean SupplierService service;
    /**
     * Le contrôleur a gagné une seconde dépendance avec la prédiction de risque
     * fournisseur ; sans ce double, la tranche @WebMvcTest ne peut plus construire
     * le contexte et TOUS les tests de la classe échouent d'un coup — ce qui masque
     * la cause réelle derrière vingt erreurs identiques.
     */
    @MockitoBean SupplierRiskPredictionService riskPredictionService;
    @MockitoBean SupplierNcReportService ncReportService;
    ObjectMapper om;

    static final UUID SUP = UUID.randomUUID();
    static final UUID CHILD = UUID.randomUUID();
    static final UUID TENANT = UUID.randomUUID();
    static final UUID USER = UUID.randomUUID();

    @BeforeEach
    void setup() {
        om = new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    @Test @WithMockUser
    void list_returns200() throws Exception {
        when(service.list(any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(resp())));
        mockMvc.perform(get("/api/v1/suppliers"))
                .andExpect(status().isOk());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_returns201() throws Exception {
        when(service.create(any())).thenReturn(resp());
        SupplierDto.CreateSupplierRequest req = new SupplierDto.CreateSupplierRequest(
                "acme", "Acme", "FR", "ops@acme.test", SupplierType.COMPONENT, USER);
        mockMvc.perform(post("/api/v1/suppliers").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(req)))
                .andExpect(status().isCreated());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_invalidCountryCode_returns400() throws Exception {
        String body = "{\"code\":\"x\",\"name\":\"n\",\"countryCode\":\"FRA\","
                + "\"supplierType\":\"COMPONENT\",\"createdBy\":\"" + USER + "\"}";
        mockMvc.perform(post("/api/v1/suppliers").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_invalidEmail_returns400() throws Exception {
        String body = "{\"code\":\"x\",\"name\":\"n\",\"contactEmail\":\"not-an-email\","
                + "\"supplierType\":\"COMPONENT\",\"createdBy\":\"" + USER + "\"}";
        mockMvc.perform(post("/api/v1/suppliers").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void create_invalidCode_returns400() throws Exception {
        String body = "{\"code\":\"bad code\",\"name\":\"n\",\"supplierType\":\"COMPONENT\","
                + "\"createdBy\":\"" + USER + "\"}";
        mockMvc.perform(post("/api/v1/suppliers").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser
    void get_notFound_returns404() throws Exception {
        when(service.get(SUP)).thenThrow(new SupplierNotFoundException(SUP));
        mockMvc.perform(get("/api/v1/suppliers/{id}", SUP))
                .andExpect(status().isNotFound());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void update_patches() throws Exception {
        when(service.update(any(), any())).thenReturn(resp());
        mockMvc.perform(patch("/api/v1/suppliers/{id}", SUP).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"renamed\"}"))
                .andExpect(status().isOk());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void delete_returns204() throws Exception {
        mockMvc.perform(delete("/api/v1/suppliers/{id}", SUP).with(csrf()))
                .andExpect(status().isNoContent());
        verify(service).delete(SUP);
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void changeStatus_returns200() throws Exception {
        when(service.changeStatus(eq(SUP), eq(SupplierStatus.APPROVED), any())).thenReturn(resp());
        SupplierDto.StatusChangeRequest req = new SupplierDto.StatusChangeRequest(USER, "ok");
        mockMvc.perform(post("/api/v1/suppliers/{id}/status/{target}", SUP, "APPROVED").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(req)))
                .andExpect(status().isOk());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void changeStatus_invalidTransition_returns409() throws Exception {
        when(service.changeStatus(eq(SUP), eq(SupplierStatus.APPROVED), any()))
                .thenThrow(new SupplierStateException("not allowed"));
        SupplierDto.StatusChangeRequest req = new SupplierDto.StatusChangeRequest(USER, null);
        mockMvc.perform(post("/api/v1/suppliers/{id}/status/{target}", SUP, "APPROVED").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(req)))
                .andExpect(status().isConflict());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void changeStatus_missingActor_returns400() throws Exception {
        // actorUserId est @NotNull
        mockMvc.perform(post("/api/v1/suppliers/{id}/status/{target}", SUP, "APPROVED").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser
    void statistics_returns200() throws Exception {
        when(service.statistics(SUP)).thenReturn(new SupplierDto.SupplierStatistics(
                SUP, 80, SupplierStatus.APPROVED, 2L, 5L, 1L, LocalDate.parse("2026-02-01")));
        mockMvc.perform(get("/api/v1/suppliers/{id}/statistics", SUP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(80))
                .andExpect(jsonPath("$.openNonConformities").value(2));
    }

    // ----- audits, NC, certs -----

    @Test @WithMockUser
    void listAudits_returns200() throws Exception {
        when(service.listAudits(eq(SUP), any())).thenReturn(new PageImpl<>(List.of(audit())));
        mockMvc.perform(get("/api/v1/suppliers/{id}/audits", SUP))
                .andExpect(status().isOk());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void addAudit_returns201() throws Exception {
        when(service.addAudit(eq(SUP), any())).thenReturn(audit());
        SupplierDto.CreateAuditRequest req = new SupplierDto.CreateAuditRequest(
                LocalDate.parse("2026-04-01"), 88, USER, "ok", 0, 1, 2);
        mockMvc.perform(post("/api/v1/suppliers/{id}/audits", SUP).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(req)))
                .andExpect(status().isCreated());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void addAudit_scoreOutOfRange_returns400() throws Exception {
        String body = "{\"auditedOn\":\"2026-04-01\",\"score\":150}";
        mockMvc.perform(post("/api/v1/suppliers/{id}/audits", SUP).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser
    void addNc_returns201() throws Exception {
        when(service.addNonConformity(eq(SUP), any())).thenReturn(ncResp());
        SupplierDto.CreateNonConformityRequest req = new SupplierDto.CreateNonConformityRequest(
                "LOT-1", "issue", NonConformitySeverity.MAJOR, LocalDate.parse("2026-05-01"),
                "PN-1", 12, true, false, null, null, null, null);
        mockMvc.perform(post("/api/v1/suppliers/{id}/non-conformities", SUP).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.partNumber").value("PN-1"))
                .andExpect(jsonPath("$.eightDRequested").value(true));
    }

    @Test @WithMockUser
    void addNc_withoutPartNumberOrQuantity_returns400() throws Exception {
        String body = "{\"severity\":\"MAJOR\",\"detectedOn\":\"2026-05-01\",\"partNumber\":\"  \"}";
        mockMvc.perform(post("/api/v1/suppliers/{id}/non-conformities", SUP).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        verify(service, never()).addNonConformity(any(), any());
    }

    @Test @WithMockUser
    void addNc_zeroQuantity_returns400() throws Exception {
        String body = "{\"severity\":\"MAJOR\",\"detectedOn\":\"2026-05-01\","
                + "\"partNumber\":\"PN-1\",\"partQuantity\":0}";
        mockMvc.perform(post("/api/v1/suppliers/{id}/non-conformities", SUP).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void updateNc_blankPartNumber_returns400() throws Exception {
        mockMvc.perform(patch("/api/v1/suppliers/{id}/non-conformities/{ncId}", SUP, CHILD)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"partNumber\":\"   \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser
    void listAllNc_passesFilters() throws Exception {
        when(service.listAllNonConformities(eq(SUP), eq(NonConformityStatus.OPEN),
                eq(NonConformitySeverity.CRITICAL), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(ncResp())));
        mockMvc.perform(get("/api/v1/suppliers/non-conformities")
                        .param("supplierId", SUP.toString())
                        .param("status", "OPEN")
                        .param("severity", "CRITICAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].supplierName").value("Acme"));
    }

    @Test @WithMockUser
    void ncReport_returnsPdfAttachment() throws Exception {
        when(ncReportService.render(SUP, CHILD)).thenReturn("%PDF-1.7".getBytes());
        mockMvc.perform(get("/api/v1/suppliers/{id}/non-conformities/{ncId}/report", SUP, CHILD))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("nc-fournisseur-" + CHILD + ".pdf")));
    }

    @Test @WithMockUser
    void ncReport_unknownNc_returns404() throws Exception {
        when(ncReportService.render(SUP, CHILD)).thenThrow(new SupplierChildNotFoundException("Non-conformity", CHILD));
        mockMvc.perform(get("/api/v1/suppliers/{id}/non-conformities/{ncId}/report", SUP, CHILD))
                .andExpect(status().isNotFound());
    }

    @Test @WithMockUser(roles = "QUALITY_MANAGER")
    void updateNc_childNotFound_returns404() throws Exception {
        when(service.updateNonConformity(eq(SUP), eq(CHILD), any()))
                .thenThrow(new SupplierChildNotFoundException("Non-conformity", CHILD));
        mockMvc.perform(patch("/api/v1/suppliers/{id}/non-conformities/{ncId}", SUP, CHILD)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isNotFound());
    }

    @Test @WithMockUser
    void addCert_returns201() throws Exception {
        when(service.addCertificate(eq(SUP), any())).thenReturn(certResp());
        SupplierDto.CreateCertificateRequest req = new SupplierDto.CreateCertificateRequest(
                "iso-9001", "REF", LocalDate.parse("2024-01-01"),
                LocalDate.parse("2027-01-01"), null);
        mockMvc.perform(post("/api/v1/suppliers/{id}/certificates", SUP).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(req)))
                .andExpect(status().isCreated());
    }

    @Test @WithMockUser
    void addCert_invalidStandardCode_returns400() throws Exception {
        String body = "{\"standardCode\":\"BAD-CODE\",\"issuedOn\":\"2024-01-01\","
                + "\"expiresOn\":\"2027-01-01\"}";
        mockMvc.perform(post("/api/v1/suppliers/{id}/certificates", SUP).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test @WithMockUser
    void deleteCert_returns204() throws Exception {
        mockMvc.perform(delete("/api/v1/suppliers/{id}/certificates/{certId}", SUP, CHILD)
                        .with(csrf()))
                .andExpect(status().isNoContent());
        verify(service).deleteCertificate(SUP, CHILD);
    }

    // --- factories ---

    // ======================= LES DROITS DU MODULE =======================
    //
    // Les dix-huit routes de ce module tombaient sous le seul
    // `.anyRequest().authenticated()` : n'importe quel compte du client --
    // utilisateur, auditeur de cabinet invite pour la semaine -- pouvait radier
    // un fournisseur ou effacer son certificat. Rien dans le catalogue des
    // droits ne portait le mot « supplier », donc rien ne pouvait se decocher
    // dans la console. Ces bancs tombent si la garde disparait.

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("UN UTILISATEUR NE RADIE PAS un fournisseur : referencer, c'est decider a qui on achete")
    void unUtilisateurNeSupprimePasUnFournisseur() throws Exception {
        mockMvc.perform(delete("/api/v1/suppliers/" + SUP).with(csrf()))
                .andExpect(status().isForbidden());

        verify(service, never()).delete(any());
    }

    @Test
    @WithMockUser(roles = "AUDITOR")
    @DisplayName("UN AUDITEUR NE SUSPEND PAS un fournisseur : constater n'est pas arreter une ligne")
    void unAuditeurNeChangePasLeStatut() throws Exception {
        mockMvc.perform(post("/api/v1/suppliers/" + SUP + "/status/SUSPENDED").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actorUserId\":\"" + USER + "\"}"))
                .andExpect(status().isForbidden());

        verify(service, never()).changeStatus(any(), any(), any());
    }

    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("UN UTILISATEUR N'INSTRUIT PAS un ecart : reclamer un 8D engage la relation")
    void unUtilisateurNInstruitPasUnEcart() throws Exception {
        mockMvc.perform(patch("/api/v1/suppliers/" + SUP + "/non-conformities/" + CHILD).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isForbidden());

        verify(service, never()).updateNonConformity(any(), any(), any());
    }

    /**
     * ET POURTANT IL DECLARE. Un ecart constate au deballage est un FAIT, et
     * celui qui le constate doit pouvoir l'ecrire : {@code supplier.nc.declare}
     * est accordee a l'utilisateur comme {@code nc.create} l'est.
     */
    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("UN UTILISATEUR DECLARE un ecart sur une livraison")
    void unUtilisateurDeclareUnEcart() throws Exception {
        when(service.addNonConformity(eq(SUP), any())).thenReturn(ncResp());

        mockMvc.perform(post("/api/v1/suppliers/" + SUP + "/non-conformities").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(new SupplierDto.CreateNonConformityRequest(
                                "LOT-1", "issue", NonConformitySeverity.MAJOR,
                                LocalDate.parse("2026-05-01"), "PN-1", 12, true, false, null, null, null, null))))
                .andExpect(status().isCreated());
    }

    /** La LECTURE reste ouverte : le panel et ses scores se consultent. */
    @Test
    @WithMockUser(roles = "USER")
    @DisplayName("LA LECTURE RESTE OUVERTE a tout authentifie")
    void laLectureResteOuverte() throws Exception {
        when(service.list(any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(resp())));

        mockMvc.perform(get("/api/v1/suppliers")).andExpect(status().isOk());
    }

    private SupplierDto.SupplierResponse resp() {
        return new SupplierDto.SupplierResponse(
                SUP, TENANT, "acme", "Acme", "FR", "ops@acme.test",
                SupplierType.COMPONENT, SupplierStatus.PROSPECT, 100, null,
                null, null, USER, Instant.now(), Instant.now());
    }

    private SupplierDto.AuditResponse audit() {
        return new SupplierDto.AuditResponse(
                CHILD, TENANT, SUP, LocalDate.parse("2026-04-01"),
                88, USER, "summary", 0, 1, 2, Instant.now());
    }

    private SupplierDto.NonConformityResponse ncResp() {
        return new SupplierDto.NonConformityResponse(
                CHILD, TENANT, SUP, "acme", "Acme", "Sup-NC-2026-0001", "LOT-1", "issue",
                NonConformitySeverity.MAJOR, NonConformityStatus.OPEN,
                LocalDate.parse("2026-05-01"), null, null,
                "PN-1", 12, null, null, true, false, 0L,
                Instant.now(), Instant.now());
    }

    private SupplierDto.CertificateResponse certResp() {
        return new SupplierDto.CertificateResponse(
                CHILD, TENANT, SUP, "iso-9001", "REF",
                LocalDate.parse("2024-01-01"), LocalDate.parse("2027-01-01"),
                null, false, 0L, Instant.now(), Instant.now());
    }
}
