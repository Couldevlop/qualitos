package com.openlab.qualitos.quality.nonconformity.export.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.common.MethodSecurityTestConfig;
import com.openlab.qualitos.quality.nonconformity.NcOrigin;
import com.openlab.qualitos.quality.nonconformity.NcSeverity;
import com.openlab.qualitos.quality.nonconformity.NcStatus;
import com.openlab.qualitos.quality.nonconformity.export.application.NcExportFilter;
import com.openlab.qualitos.quality.nonconformity.export.application.NcExportService;
import com.openlab.qualitos.quality.nonconformity.export.domain.NcExportColumn;
import com.openlab.qualitos.quality.export.domain.ExportRefusedException;
import com.openlab.qualitos.quality.export.web.ExportExceptionHandler;
import com.openlab.qualitos.quality.export.web.ExportRequest;
import com.openlab.qualitos.quality.export.domain.ExportLabels;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Tag("web")
@WebMvcTest(controllers = NcExportController.class)
@Import({MethodSecurityTestConfig.class, ExportExceptionHandler.class})
class NcExportControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean NcExportService service;

    private final ObjectMapper om = new ObjectMapper();

    private String corps(Object valeur) throws Exception {
        return om.writeValueAsString(valeur);
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    @DisplayName("le classeur revient en piece jointe, au bon type et au nom demande")
    void extraitEnPieceJointe() throws Exception {
        when(service.export(anyList(), any(), any(), anyString())).thenReturn(new byte[] {80, 75});

        mockMvc.perform(post("/api/v1/nc/export.xlsx").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(new ExportRequest(
                                List.of("REFERENCE"), Map.of("REFERENCE", "Référence"),
                                Map.of(), "Réclamations", "reclamations-2026-12-03.xlsx"))))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", NcExportController.XLSX))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("reclamations-2026-12-03.xlsx")))
                .andExpect(content().bytes(new byte[] {80, 75}));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    @DisplayName("LES FILTRES DE LA LISTE ARRIVENT AU SERVICE, au MEME nom : le bouton extrait ce que l'ecran montre")
    void filtresTransmis() throws Exception {
        when(service.export(anyList(), any(), any(), anyString())).thenReturn(new byte[0]);

        mockMvc.perform(post("/api/v1/nc/export.xlsx")
                        .with(csrf())
                        .param("origin", "EXTERNAL")
                        .param("status", "OPEN", "RESOLVED")
                        .param("severity", "MAJOR")
                        .param("q", "capot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(new ExportRequest(
                                List.of("REFERENCE"), null, null, null, null))))
                .andExpect(status().isOk());

        ArgumentCaptor<NcExportFilter> filtre = ArgumentCaptor.captor();
        verify(service).export(eq(List.of("REFERENCE")), filtre.capture(), any(), anyString());
        assertThat(filtre.getValue().origin()).isEqualTo(NcOrigin.EXTERNAL);
        assertThat(filtre.getValue().status()).containsExactly(NcStatus.OPEN, NcStatus.RESOLVED);
        assertThat(filtre.getValue().severity()).isEqualTo(NcSeverity.MAJOR);
        assertThat(filtre.getValue().search()).isEqualTo("capot");
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    @DisplayName("LES MOTS DU DEMANDEUR ARRIVENT AU SERVICE : aucun libelle n'est ecrit dans le serveur")
    void libellesTransmis() throws Exception {
        when(service.export(anyList(), any(), any(), anyString())).thenReturn(new byte[0]);

        mockMvc.perform(post("/api/v1/nc/export.xlsx").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(new ExportRequest(
                                List.of("STATUS"), Map.of("STATUS", "Status"),
                                Map.of("OPEN", "Open"), "Sheet", "f.xlsx"))))
                .andExpect(status().isOk());

        ArgumentCaptor<ExportLabels> libelles = ArgumentCaptor.captor();
        verify(service).export(anyList(), any(), libelles.capture(), eq("Sheet"));
        assertThat(libelles.getValue().header("STATUS")).isEqualTo("Status");
        assertThat(libelles.getValue().value("OPEN")).isEqualTo("Open");
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    @DisplayName("un refus se LIT : 400, userMessage et la raison qui nomme le geste")
    void refusLisible() throws Exception {
        when(service.export(anyList(), any(), any(), anyString())).thenThrow(
                new ExportRefusedException("Aucune colonne choisie.",
                        List.of("Cochez au moins une colonne a extraire.")));

        mockMvc.perform(post("/api/v1/nc/export.xlsx").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(new ExportRequest(
                                List.of("REFERENCE"), null, null, null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.userMessage").value("Aucune colonne choisie."))
                .andExpect(jsonPath("$.reasons[0]").value("Cochez au moins une colonne a extraire."));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    @DisplayName("sans colonne cochee, la demande est refusee des la validation")
    void sansColonne() throws Exception {
        mockMvc.perform(post("/api/v1/nc/export.xlsx").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(new ExportRequest(
                                List.of(), null, null, null, null))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("un saut de ligne dans le nom de fichier NE COUPE PAS l'en-tete HTTP")
    void nomDeFichierAssaini() {
        assertThat(NcExportController.nomDeFichier("a\r\nX-Injecte: 1.xlsx"))
                .isEqualTo("aX-Injecte: 1.xlsx");
        assertThat(NcExportController.nomDeFichier("../../etc/passwd"))
                .isEqualTo("..-..-etc-passwd.xlsx");
        assertThat(NcExportController.nomDeFichier("sans-extension"))
                .isEqualTo("sans-extension.xlsx");
        assertThat(NcExportController.nomDeFichier("  ")).isEqualTo("export.xlsx");
        assertThat(NcExportController.nomDeFichier(null)).isEqualTo("export.xlsx");
    }

    @Test
    @DisplayName("un nom d'onglet refuse par Excel est corrige, pas transmis tel quel")
    void ongletAssaini() {
        // Un nom refuse ferait echouer l'ecriture entiere : un classeur vide
        // pour un nom d'onglet.
        assertThat(NcExportController.onglet("Ecarts/2026[Q4]")).isEqualTo("Ecarts 2026 Q4");
        assertThat(NcExportController.onglet("x".repeat(40))).hasSize(31);
        assertThat(NcExportController.onglet("   ")).isEqualTo("Export");
        assertThat(NcExportController.onglet(null)).isEqualTo("Export");
        assertThat(NcExportController.onglet("[]")).isEqualTo("Export");
    }
}
