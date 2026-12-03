package com.openlab.qualitos.quality.supplier.export.application;

import com.openlab.qualitos.quality.export.domain.ExportLabels;
import com.openlab.qualitos.quality.export.domain.ExportLimits;
import com.openlab.qualitos.quality.export.domain.ExportRefusedException;
import com.openlab.qualitos.quality.supplier.export.domain.SupplierNcExportRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * L'extraction des écarts fournisseurs, orchestrée.
 *
 * <p>Avec des ports simulés, sans Spring : c'est ce que permet un service
 * d'application qui reste une classe simple (§18.3 #5).
 *
 * <p>Ce qui compte ici : la sélection est validée AVANT toute lecture, la
 * borne de lignes refuse plutôt que de tronquer, et le client vient du port,
 * jamais d'un paramètre.
 */
class SupplierNcExportServiceTest {

    static final UUID CLIENT = UUID.randomUUID();
    static final SupplierNcExportFilter TOUT = new SupplierNcExportFilter(null, null, null);

    SupplierNcExportRowsPort rows;
    SupplierNcWorkbookPort workbook;
    SupplierTenantProvider tenants;
    SupplierNcExportService service;

    @BeforeEach
    void setUp() {
        rows = mock(SupplierNcExportRowsPort.class);
        workbook = mock(SupplierNcWorkbookPort.class);
        tenants = mock(SupplierTenantProvider.class);
        when(tenants.requireTenantId()).thenReturn(CLIENT);
        when(workbook.render(anyString(), anyList(), anyList())).thenReturn(new byte[] {80, 75});
        service = new SupplierNcExportService(rows, workbook, tenants);
    }

    private static SupplierNcExportRow ligne(String reference) {
        return new SupplierNcExportRow(reference, "FRN-004", "Aciers du Nord", "L-4471",
                "CAP-12", 240, "Jeu.", "MAJOR", "OPEN", LocalDate.of(2026, 11, 2), null, null,
                true, false, 0L, Instant.parse("2026-11-02T08:00:00Z"));
    }

    private static List<SupplierNcExportRow> lignes(int combien) {
        List<SupplierNcExportRow> l = new ArrayList<>(combien);
        for (int i = 0; i < combien; i++) {
            l.add(ligne("Sup-NC-" + i));
        }
        return l;
    }

    @Test
    @DisplayName("le classeur porte les en-tetes choisis et une ligne par ecart")
    void rendLeClasseur() {
        when(rows.rows(eq(CLIENT), any(), anyInt())).thenReturn(lignes(2));

        byte[] contenu = service.export(List.of("REFERENCE", "STATUS"), TOUT,
                new ExportLabels(Map.of("REFERENCE", "Référence", "STATUS", "Statut"),
                        Map.of("OPEN", "Ouverte")), "Ecarts fournisseurs");

        assertThat(contenu).containsExactly(80, 75);
        ArgumentCaptor<List<String>> entetes = ArgumentCaptor.captor();
        ArgumentCaptor<List<List<String>>> cellules = ArgumentCaptor.captor();
        verify(workbook).render(eq("Ecarts fournisseurs"), entetes.capture(), cellules.capture());
        assertThat(entetes.getValue()).containsExactly("Référence", "Statut");
        assertThat(cellules.getValue()).hasSize(2);
        assertThat(cellules.getValue().get(0)).containsExactly("Sup-NC-0", "Ouverte");
    }

    @Test
    @DisplayName("L'ORDRE DU FICHIER EST CELUI DU MODELE, pas celui des cases cochees")
    void ordreDuModele() {
        when(rows.rows(eq(CLIENT), any(), anyInt())).thenReturn(lignes(1));

        service.export(List.of("STATUS", "REFERENCE"), TOUT, ExportLabels.none(), "S");

        ArgumentCaptor<List<String>> entetes = ArgumentCaptor.captor();
        verify(workbook).render(anyString(), entetes.capture(), anyList());
        assertThat(entetes.getValue()).containsExactly("REFERENCE", "STATUS");
    }

    @Test
    @DisplayName("LA SELECTION EST VALIDEE AVANT TOUTE LECTURE : rien n'est lu pour rien")
    void selectionAvantLecture() {
        assertThatThrownBy(() -> service.export(List.of(), TOUT, ExportLabels.none(), "S"))
                .isInstanceOf(ExportRefusedException.class);

        verify(rows, never()).rows(any(), any(), anyInt());
        verify(tenants, never()).requireTenantId();
    }

    @Test
    @DisplayName("une colonne inconnue refuse TOUT, et dit les noms acceptes")
    void colonneInconnue() {
        assertThatThrownBy(() -> service.export(List.of("REFERENCE", "SALAIRE"), TOUT,
                ExportLabels.none(), "S"))
                .isInstanceOf(ExportRefusedException.class)
                .hasMessageContaining("SALAIRE");

        verify(rows, never()).rows(any(), any(), anyInt());
    }

    @Test
    @DisplayName("UNE LIGNE DE PLUS QUE LA BORNE est demandee : c'est ce qui distingue « juste assez » de « trop »")
    void demandeUneLigneDePlus() {
        when(rows.rows(eq(CLIENT), any(), anyInt())).thenReturn(List.of());

        service.export(List.of("REFERENCE"), TOUT, ExportLabels.none(), "S");

        verify(rows).rows(CLIENT, TOUT, ExportLimits.MAX_LIGNES + 1);
    }

    @Test
    @DisplayName("exactement la borne s'extrait")
    void exactementLaBorne() {
        when(rows.rows(eq(CLIENT), any(), anyInt())).thenReturn(lignes(ExportLimits.MAX_LIGNES));

        assertThat(service.export(List.of("REFERENCE"), TOUT, ExportLabels.none(), "S"))
                .isNotEmpty();
    }

    @Test
    @DisplayName("AU-DELA DE LA BORNE ON REFUSE : un fichier tronque passerait pour complet")
    void auDelaDeLaBorne() {
        when(rows.rows(eq(CLIENT), any(), anyInt()))
                .thenReturn(lignes(ExportLimits.MAX_LIGNES + 1));

        assertThatThrownBy(() -> service.export(List.of("REFERENCE"), TOUT,
                ExportLabels.none(), "S"))
                .isInstanceOf(ExportRefusedException.class)
                .hasMessageContaining("fournisseurs");

        verify(workbook, never()).render(anyString(), anyList(), anyList());
    }

    @Test
    @DisplayName("LE CLIENT VIENT DU PORT, jamais d'un parametre (§18.2 #2)")
    void clientDuPort() {
        when(rows.rows(eq(CLIENT), any(), anyInt())).thenReturn(List.of());

        service.export(List.of("REFERENCE"), TOUT, ExportLabels.none(), "S");

        verify(tenants).requireTenantId();
        verify(rows).rows(eq(CLIENT), any(), anyInt());
    }

    @Test
    @DisplayName("un registre vide rend un classeur a en-tetes seuls, et non une erreur")
    void registreVide() {
        when(rows.rows(eq(CLIENT), any(), anyInt())).thenReturn(List.of());

        service.export(List.of("REFERENCE"), TOUT, ExportLabels.none(), "S");

        ArgumentCaptor<List<List<String>>> cellules = ArgumentCaptor.captor();
        verify(workbook).render(anyString(), anyList(), cellules.capture());
        assertThat(cellules.getValue()).isEmpty();
    }
}
