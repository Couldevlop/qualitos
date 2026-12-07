package com.openlab.qualitos.quality.supplier.export.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.common.MethodSecurityTestConfig;
import com.openlab.qualitos.quality.export.domain.ExportLabels;
import com.openlab.qualitos.quality.export.domain.ExportRefusedException;
import com.openlab.qualitos.quality.export.web.ExportExceptionHandler;
import com.openlab.qualitos.quality.export.web.ExportRequest;
import com.openlab.qualitos.quality.supplier.NonConformitySeverity;
import com.openlab.qualitos.quality.supplier.NonConformityStatus;
import com.openlab.qualitos.quality.supplier.export.application.SupplierNcExportFilter;
import com.openlab.qualitos.quality.supplier.export.application.SupplierNcExportService;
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
import java.util.UUID;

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

/**
 * La route d'extraction des écarts fournisseurs.
 *
 * <p>Ce qui compte ici : les filtres arrivent AUX MÊMES NOMS que sur la liste,
 * les mots viennent du demandeur, un refus se lit, et les deux noms qu'il
 * fournit — fichier et onglet — sont assainis avant d'entrer dans un en-tête
 * HTTP et dans un classeur.
 */
@Tag("web")
@WebMvcTest(controllers = SupplierNcExportController.class)
@Import({MethodSecurityTestConfig.class, ExportExceptionHandler.class})
class SupplierNcExportControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean SupplierNcExportService service;

    private static final String ROUTE = "/api/v1/suppliers/non-conformities/export.xlsx";

    private final ObjectMapper om = new ObjectMapper();

    private String corps(Object valeur) throws Exception {
        return om.writeValueAsString(valeur);
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    @DisplayName("le classeur revient en piece jointe, au bon type et au nom demande")
    void extraitEnPieceJointe() throws Exception {
        when(service.export(anyList(), any(), any(), anyString())).thenReturn(new byte[] {80, 75});

        mockMvc.perform(post(ROUTE).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(new ExportRequest(
                                List.of("REFERENCE"), Map.of("REFERENCE", "Référence"),
                                Map.of(), "Ecarts fournisseurs",
                                "nc-fournisseurs-2026-12-03.xlsx"))))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", SupplierNcExportController.XLSX))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("nc-fournisseurs-2026-12-03.xlsx")))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(new byte[] {80, 75}));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    @DisplayName("LES TROIS FILTRES DE LA LISTE ARRIVENT AU SERVICE, aux MEMES noms")
    void filtresTransmis() throws Exception {
        when(service.export(anyList(), any(), any(), anyString())).thenReturn(new byte[0]);
        UUID fournisseur = UUID.randomUUID();

        mockMvc.perform(post(ROUTE).with(csrf())
                        .param("supplierId", fournisseur.toString())
                        .param("status", "RESOLVED")
                        .param("severity", "CRITICAL")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(new ExportRequest(
                                List.of("REFERENCE"), null, null, null, null))))
                .andExpect(status().isOk());

        ArgumentCaptor<SupplierNcExportFilter> filtre = ArgumentCaptor.captor();
        verify(service).export(eq(List.of("REFERENCE")), filtre.capture(), any(), anyString());
        assertThat(filtre.getValue().supplierId()).isEqualTo(fournisseur);
        assertThat(filtre.getValue().status()).isEqualTo(NonConformityStatus.RESOLVED);
        assertThat(filtre.getValue().severity()).isEqualTo(NonConformitySeverity.CRITICAL);
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    @DisplayName("LES MOTS DU DEMANDEUR ARRIVENT AU SERVICE : aucun libelle n'est ecrit dans le serveur")
    void libellesTransmis() throws Exception {
        when(service.export(anyList(), any(), any(), anyString())).thenReturn(new byte[0]);

        mockMvc.perform(post(ROUTE).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(new ExportRequest(
                                List.of("STATUS"), Map.of("STATUS", "Status"),
                                Map.of("OPEN", "Open", "YES", "Yes"), "Sheet", "f.xlsx"))))
                .andExpect(status().isOk());

        ArgumentCaptor<ExportLabels> libelles = ArgumentCaptor.captor();
        verify(service).export(anyList(), any(), libelles.capture(), eq("Sheet"));
        assertThat(libelles.getValue().header("STATUS")).isEqualTo("Status");
        assertThat(libelles.getValue().value("OPEN")).isEqualTo("Open");
        assertThat(libelles.getValue().value("YES")).isEqualTo("Yes");
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    @DisplayName("un refus se LIT : 400, userMessage et la raison qui nomme le geste")
    void refusLisible() throws Exception {
        when(service.export(anyList(), any(), any(), anyString())).thenThrow(
                new ExportRefusedException("Aucune colonne choisie.",
                        List.of("Cochez au moins une colonne a extraire.")));

        mockMvc.perform(post(ROUTE).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(new ExportRequest(
                                List.of("REFERENCE"), null, null, null, null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.userMessage").value("Aucune colonne choisie."))
                .andExpect(jsonPath("$.reasons[0]")
                        .value("Cochez au moins une colonne a extraire."));
    }

    @Test
    @WithMockUser(roles = "QUALITY_MANAGER")
    @DisplayName("sans colonne cochee, la demande est refusee des la validation")
    void sansColonne() throws Exception {
        mockMvc.perform(post(ROUTE).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corps(new ExportRequest(List.of(), null, null, null, null))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("un saut de ligne dans le nom de fichier NE COUPE PAS l'en-tete HTTP")
    void nomDeFichierAssaini() {
        assertThat(SupplierNcExportController.nomDeFichier("a\r\nX-Injecte: 1.xlsx"))
                .isEqualTo("aX-Injecte: 1.xlsx");
        assertThat(SupplierNcExportController.nomDeFichier("../../etc/passwd"))
                .isEqualTo("..-..-etc-passwd.xlsx");
        assertThat(SupplierNcExportController.nomDeFichier("sans-extension"))
                .isEqualTo("sans-extension.xlsx");
        assertThat(SupplierNcExportController.nomDeFichier("  ")).isEqualTo("export.xlsx");
        assertThat(SupplierNcExportController.nomDeFichier(null)).isEqualTo("export.xlsx");
    }

    @Test
    @DisplayName("un nom d'onglet refuse par Excel est corrige, pas transmis tel quel")
    void ongletAssaini() {
        assertThat(SupplierNcExportController.onglet("Ecarts/2026[Q4]"))
                .isEqualTo("Ecarts 2026 Q4");
        assertThat(SupplierNcExportController.onglet("x".repeat(40))).hasSize(31);
        assertThat(SupplierNcExportController.onglet("   ")).isEqualTo("Export");
        assertThat(SupplierNcExportController.onglet(null)).isEqualTo("Export");
        assertThat(SupplierNcExportController.onglet("[]")).isEqualTo("Export");
    }
}
