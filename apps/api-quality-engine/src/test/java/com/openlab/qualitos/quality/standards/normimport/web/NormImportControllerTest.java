package com.openlab.qualitos.quality.standards.normimport.web;

import com.openlab.qualitos.quality.common.MethodSecurityTestConfig;
import com.openlab.qualitos.quality.standards.normimport.application.InvalidNormException;
import com.openlab.qualitos.quality.standards.normimport.application.NormImportService;
import com.openlab.qualitos.quality.standards.normimport.application.RightsNotConfirmedException;
import com.openlab.qualitos.quality.standards.normimport.application.UnreadableWorkbookException;
import com.openlab.qualitos.quality.standards.normimport.domain.ImportIssue;
import com.openlab.qualitos.quality.standards.normimport.domain.ImportedNorm;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("web")
@WebMvcTest(controllers = NormImportController.class)
@Import({MethodSecurityTestConfig.class, NormImportExceptionHandler.class})
class NormImportControllerTest {

    static final String TEMPLATE = "/api/v1/standards/imports/template.xlsx";
    static final String IMPORT = "/api/v1/document-files/standards-imports";
    static final String PREVIEW = IMPORT + "/preview";
    static final byte[] BYTES = {1, 2};
    static final MockMultipartFile FILE = new MockMultipartFile("file", "n.xlsx", NormImportController.XLSX, BYTES);

    @Autowired MockMvc mockMvc;
    @MockitoBean NormImportService service;

    @Test
    @WithMockUser(roles = "ADMIN_TENANT")
    void l_administrateur_telecharge_le_modele_et_voit_l_apercu() throws Exception {
        when(service.template()).thenReturn(BYTES);
        mockMvc.perform(get(TEMPLATE)).andExpect(status().isOk()).andExpect(content().bytes(BYTES))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("modele-import-norme.xlsx")));

        when(service.preview(BYTES)).thenReturn(new NormImportService.Preview(
                new ImportedNorm("A1", "Atelier", "1", "", List.of()), 0, 0, 0,
                List.of(ImportIssue.codeAlreadyUsed("A1")), 1, false));
        mockMvc.perform(multipart(PREVIEW).file(FILE).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.norm.code").value("A1"))
                .andExpect(jsonPath("$.importable").value(false))
                .andExpect(jsonPath("$.issues[0].code").value("CODE_ALREADY_USED"));
    }

    @Test
    @WithMockUser(roles = "ADMIN_TENANT")
    void l_import_transmet_les_attestations_qui_valent_non_par_defaut() throws Exception {
        UUID adoption = UUID.randomUUID();
        when(service.importNorm(any(), anyBoolean(), anyBoolean()))
                .thenReturn(new NormImportService.Imported(UUID.randomUUID(), adoption, "A1"));

        mockMvc.perform(multipart(IMPORT).file(FILE).param("rightsConfirmed", "true").with(csrf()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.adoptionId").value(adoption.toString()));
        verify(service).importNorm(BYTES, true, false);
        mockMvc.perform(multipart(IMPORT).file(FILE).param("rightsConfirmed", "true").param("aiTextAllowed", "true")
                .with(csrf())).andExpect(status().isCreated());
        verify(service).importNorm(BYTES, true, true);
    }

    @Test
    @WithMockUser(roles = "ADMIN_TENANT")
    void chaque_refus_dit_sa_raison() throws Exception {
        when(service.importNorm(any(), anyBoolean(), anyBoolean()))
                .thenThrow(new RightsNotConfirmedException())
                .thenThrow(new InvalidNormException(List.of(ImportIssue.codeAlreadyUsed("A1"))));
        mockMvc.perform(multipart(IMPORT).file(FILE).with(csrf())).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.type", containsString("rights-not-confirmed")));
        mockMvc.perform(multipart(IMPORT).file(FILE).with(csrf())).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.issues[0].code").value("CODE_ALREADY_USED"));

        when(service.preview(any())).thenThrow(new UnreadableWorkbookException("illisible"));
        mockMvc.perform(multipart(PREVIEW).file(FILE).with(csrf())).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.type", containsString("unreadable")));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    void les_autres_roles_sont_refuses() throws Exception {
        mockMvc.perform(get(TEMPLATE)).andExpect(status().isForbidden());
        mockMvc.perform(multipart(PREVIEW).file(FILE).with(csrf())).andExpect(status().isForbidden());
        mockMvc.perform(multipart(IMPORT).file(FILE).with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
}
