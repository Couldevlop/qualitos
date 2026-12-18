package com.openlab.qualitos.quality.docs.sealed.web;

import com.openlab.qualitos.quality.common.MethodSecurityTestConfig;
import com.openlab.qualitos.quality.docs.sealed.application.SealedApprovalService;
import com.openlab.qualitos.quality.docs.sealed.application.SealedApprovalView;
import com.openlab.qualitos.quality.docs.sealed.application.SealedDocumentNotFoundException;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRefusedException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** La lecture des preuves : sa forme, son 404, et l'absence de toute écriture HTTP. */
@Tag("web")
@WebMvcTest(controllers = SealedApprovalController.class)
@Import(MethodSecurityTestConfig.class)
class SealedApprovalControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean SealedApprovalService service;

    private static final UUID DOC = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID VERSION = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Test
    @WithMockUser(roles = "USER")
    void the_proofs_have_the_shape_the_screen_expects() throws Exception {
        when(service.list(DOC)).thenReturn(List.of(new SealedApprovalView(VERSION, 2, "procedure",
                UUID.randomUUID(), "2.0", "a".repeat(64), "tx-1", Instant.parse("2026-12-18T10:00:00Z"),
                List.of(new SealedApprovalView.Signatory("Claire Martin", "Responsable qualité",
                        Instant.parse("2026-12-17T10:00:00Z"))))));

        mockMvc.perform(get("/api/v1/documents/{id}/sealed-approvals", DOC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].versionId").value(VERSION.toString()))
                .andExpect(jsonPath("$[0].versionNumber").value(2))
                .andExpect(jsonPath("$[0].source").value("procedure"))
                .andExpect(jsonPath("$[0].sourceVersion").value("2.0"))
                .andExpect(jsonPath("$[0].sealedHash").value("a".repeat(64)))
                .andExpect(jsonPath("$[0].anchorTxRef").value("tx-1"))
                .andExpect(jsonPath("$[0].signatories[0].displayName").value("Claire Martin"))
                .andExpect(jsonPath("$[0].signatories[0].function").value("Responsable qualité"))
                .andExpect(jsonPath("$[0].signatories[0].signedAt").exists())
                .andExpect(jsonPath("$[0].sealedContent").doesNotExist())
                .andExpect(jsonPath("$[0].sealSignature").doesNotExist());
    }

    @Test
    @WithMockUser(roles = "USER")
    void a_document_out_of_reach_is_404() throws Exception {
        when(service.list(DOC)).thenThrow(new SealedDocumentNotFoundException(DOC));
        mockMvc.perform(get("/api/v1/documents/{id}/sealed-approvals", DOC))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "USER")
    void a_refusal_raised_under_a_request_is_a_conflict() throws Exception {
        when(service.list(DOC)).thenThrow(new SealedApprovalRefusedException("La signature hybride du sceau ne se vérifie pas."));
        mockMvc.perform(get("/api/v1/documents/{id}/sealed-approvals", DOC))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La signature hybride du sceau ne se vérifie pas."));
    }

    @Test
    @WithMockUser(roles = "ADMIN_TENANT")
    void no_http_route_accepts_a_sealed_approval() throws Exception {
        mockMvc.perform(post("/api/v1/documents/{id}/sealed-approvals", DOC).with(csrf())
                        .contentType("application/json").content("{}"))
                .andExpect(status().is4xxClientError());
        verifyNoInteractions(service);
    }
}
