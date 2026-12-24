package com.openlab.qualitos.quality.standards.evidenceupload.web;

import com.openlab.qualitos.quality.docs.DocumentFileRejectedException;
import com.openlab.qualitos.quality.docs.DocumentFileTooLargeException;
import com.openlab.qualitos.quality.standards.AdoptionStateException;
import com.openlab.qualitos.quality.standards.EvidenceType;
import com.openlab.qualitos.quality.standards.RequirementNotFoundException;
import com.openlab.qualitos.quality.standards.evidenceupload.application.EvidenceUploadService;
import com.openlab.qualitos.quality.standards.evidenceupload.domain.EvidenceFileRejectedException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("web")
@WebMvcTest(controllers = EvidenceUploadController.class)
class EvidenceUploadControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean EvidenceUploadService service;

    static final UUID ADOPTION = UUID.randomUUID();
    static final UUID REQUIREMENT = UUID.randomUUID();
    static final UUID EVIDENCE = UUID.randomUUID();
    static final UUID DOCUMENT = UUID.randomUUID();
    static final byte[] PDF = "%PDF-1.7".getBytes(StandardCharsets.US_ASCII);
    static final String URL = "/api/v1/document-files/standards-evidence/" + ADOPTION;

    static MockMultipartFile pdf() {
        return new MockMultipartFile("file", "PV revue.pdf", "application/pdf", PDF);
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void le_fichier_devient_une_preuve_document_201() throws Exception {
        when(service.upload(any())).thenReturn(new EvidenceUploadService.UploadedEvidence(EVIDENCE, REQUIREMENT,
                "5.2.1", DOCUMENT, "PRV-20261220-091542-A1B2C3", "PV revue", "PV revue.pdf", false));

        mockMvc.perform(multipart(URL).file(pdf()).param("requirementId", REQUIREMENT.toString())
                        .param("note", "Revue 2026").with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.evidenceId").value(EVIDENCE.toString()))
                .andExpect(jsonPath("$.documentCode").value("PRV-20261220-091542-A1B2C3"))
                .andExpect(jsonPath("$.requirementCode").value("5.2.1"))
                .andExpect(jsonPath("$.image").value(false));

        ArgumentCaptor<EvidenceUploadService.UploadCommand> cmd =
                ArgumentCaptor.forClass(EvidenceUploadService.UploadCommand.class);
        verify(service).upload(cmd.capture());
        assertThat(cmd.getValue().adoptionId()).isEqualTo(ADOPTION);
        assertThat(cmd.getValue().requirementId()).isEqualTo(REQUIREMENT);
        assertThat(cmd.getValue().type()).isEqualTo(EvidenceType.DOCUMENT);
        assertThat(cmd.getValue().note()).isEqualTo("Revue 2026");
        assertThat(cmd.getValue().fileName()).isEqualTo("PV revue.pdf");
        assertThat(cmd.getValue().contentType()).isEqualTo("application/pdf");
        assertThat(cmd.getValue().content()).isEqualTo(PDF);
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void le_type_choisi_est_garde_et_un_type_inconnu_refuse() throws Exception {
        mockMvc.perform(multipart(URL).file(pdf()).param("requirementId", REQUIREMENT.toString())
                        .param("evidenceType", "INCONNU").with(csrf()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);

        mockMvc.perform(multipart(URL).file(pdf()).param("requirementId", REQUIREMENT.toString())
                        .param("evidenceType", "AUDIT").with(csrf()))
                .andExpect(status().isCreated());
        ArgumentCaptor<EvidenceUploadService.UploadCommand> cmd =
                ArgumentCaptor.forClass(EvidenceUploadService.UploadCommand.class);
        verify(service).upload(cmd.capture());
        assertThat(cmd.getValue().type()).isEqualTo(EvidenceType.AUDIT);
    }

    @Test
    @WithMockUser(roles = "USER")
    void sans_le_droit_d_ecrire_dans_la_ged_rien_n_est_depose() throws Exception {
        mockMvc.perform(multipart(URL).file(pdf()).param("requirementId", REQUIREMENT.toString()).with(csrf()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void sans_jeton_rien_n_est_depose() throws Exception {
        mockMvc.perform(multipart(URL).file(pdf()).param("requirementId", REQUIREMENT.toString()).with(csrf()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void sans_exigence_ou_sans_fichier_la_demande_est_refusee() throws Exception {
        mockMvc.perform(multipart(URL).file(pdf()).with(csrf())).andExpect(status().isBadRequest());
        mockMvc.perform(multipart(URL).param("requirementId", REQUIREMENT.toString()).with(csrf()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void une_note_trop_longue_est_refusee() throws Exception {
        mockMvc.perform(multipart(URL).file(pdf()).param("requirementId", REQUIREMENT.toString())
                        .param("note", "x".repeat(EvidenceUploadController.MAX_NOTE + 1)).with(csrf()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void un_fichier_vide_repond_400() throws Exception {
        when(service.upload(any())).thenThrow(new EvidenceFileRejectedException("Empty file"));
        mockMvc.perform(multipart(URL).file(pdf()).param("requirementId", REQUIREMENT.toString()).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value(endsWith("standard-evidence-file-invalid")))
                .andExpect(jsonPath("$.detail").value("Empty file"));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void les_refus_de_la_ged_gardent_leur_statut() throws Exception {
        when(service.upload(any())).thenThrow(new DocumentFileRejectedException("File content does not match its type"));
        mockMvc.perform(multipart(URL).file(pdf()).param("requirementId", REQUIREMENT.toString()).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("File content does not match its type"));

        doThrow(new DocumentFileTooLargeException("quota")).when(service).upload(any());
        mockMvc.perform(multipart(URL).file(pdf()).param("requirementId", REQUIREMENT.toString()).with(csrf()))
                .andExpect(status().isPayloadTooLarge());
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void les_refus_du_standards_hub_gardent_leur_statut() throws Exception {
        when(service.upload(any())).thenThrow(new RequirementNotFoundException(REQUIREMENT));
        mockMvc.perform(multipart(URL).file(pdf()).param("requirementId", REQUIREMENT.toString()).with(csrf()))
                .andExpect(status().isNotFound());

        doThrow(new AdoptionStateException("Adoption retirée")).when(service).upload(any());
        mockMvc.perform(multipart(URL).file(pdf()).param("requirementId", REQUIREMENT.toString()).with(csrf()))
                .andExpect(status().isConflict());
    }
}
