package com.openlab.qualitos.quality.nonconformity.photoanalysis.web;

import com.openlab.qualitos.quality.common.MethodSecurityTestConfig;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisService;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisView;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoAnalysisStatus;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoDefect;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoNotFoundException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoNotReadableException;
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

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("web")
@WebMvcTest(controllers = PhotoAnalysisController.class)
@Import({MethodSecurityTestConfig.class, PhotoAnalysisExceptionHandler.class})
class PhotoAnalysisControllerTest {

    static final UUID NC = UUID.randomUUID();
    static final UUID PHOTO = UUID.randomUUID();
    static final String BASE = "/api/v1/nc/" + NC + "/photos";
    static final Instant NOW = Instant.parse("2026-12-24T09:00:00Z");

    @Autowired MockMvc mockMvc;
    @MockitoBean PhotoAnalysisService service;

    @Test
    @WithMockUser
    void la_demande_rend_202_et_l_analyse_en_cours() throws Exception {
        when(service.start(NC, PHOTO)).thenReturn(new PhotoAnalysisView(UUID.randomUUID(), PHOTO,
                PhotoAnalysisStatus.RUNNING, null, List.of(), null, NOW, null));
        mockMvc.perform(post(BASE + "/" + PHOTO + "/defect-analysis").with(csrf()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("RUNNING"));
    }

    @Test
    @WithMockUser
    void la_liste_porte_les_defauts_lus() throws Exception {
        when(service.latest(NC)).thenReturn(List.of(new PhotoAnalysisView(UUID.randomUUID(), PHOTO,
                PhotoAnalysisStatus.DONE, "Une bielle", List.of(new PhotoDefect("Fissure", "bord", "Ligne", 70)),
                null, NOW, NOW)));
        mockMvc.perform(get(BASE + "/defect-analyses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].photoId").value(PHOTO.toString()))
                .andExpect(jsonPath("$[0].defects[0].name").value("Fissure"))
                .andExpect(jsonPath("$[0].defects[0].confidence").value(70));
    }

    @Test
    @WithMockUser
    void une_photo_introuvable_rend_404_et_un_document_422() throws Exception {
        when(service.start(NC, PHOTO)).thenThrow(new PhotoNotFoundException(PHOTO));
        mockMvc.perform(post(BASE + "/" + PHOTO + "/defect-analysis").with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/nc-photo-not-found"));

        UUID pdf = UUID.randomUUID();
        when(service.start(NC, pdf)).thenThrow(new PhotoNotReadableException());
        mockMvc.perform(post(BASE + "/" + pdf + "/defect-analysis").with(csrf()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.type").value("https://qualitos.io/errors/nc-photo-not-readable"));
    }
}
