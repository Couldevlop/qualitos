package com.openlab.qualitos.quality.nonconformity.export.application;

import com.openlab.qualitos.quality.export.domain.ExportRefusedException;
import com.openlab.qualitos.quality.export.domain.ExportLabels;
import com.openlab.qualitos.quality.export.domain.ExportLimits;
import com.openlab.qualitos.quality.nonconformity.export.domain.NcExportRow;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Des ports simules : le service se teste sans base et sans Apache POI (§18.3 #7). */
@ExtendWith(MockitoExtension.class)
class NcExportServiceTest {

    private static final UUID CLIENT = UUID.randomUUID();
    private static final NcExportFilter TOUT =
            new NcExportFilter(null, null, null, null, null, null, null);

    @Mock private NcExportRowsPort rows;
    @Mock private NcWorkbookPort workbook;
    @Mock private TenantProvider tenants;

    private NcExportService service;

    @BeforeEach
    void setUp() {
        service = new NcExportService(rows, workbook, tenants);
    }

    private static NcExportRow ecart(String reference) {
        return new NcExportRow(reference, "Titre", "Client", "PRODUCT", "Nature",
                "MAJOR", "OPEN", "EXTERNAL", "Produit", "Lot", "Marie Durand",
                Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-01T10:00:00Z"),
                null, null, null, null);
    }

    private static List<NcExportRow> lignes(int combien) {
        List<NcExportRow> l = new ArrayList<>(combien);
        for (int i = 0; i < combien; i++) {
            l.add(ecart("NC-" + i));
        }
        return l;
    }

    @Test
    @DisplayName("le classeur porte les colonnes cochees, dans les mots du demandeur")
    void extraitLesColonnesCochees() {
        when(tenants.requireTenantId()).thenReturn(CLIENT);
        when(rows.rows(eq(CLIENT), eq(TOUT), anyInt())).thenReturn(List.of(ecart("NC-1")));
        when(workbook.render(anyString(), anyList(), anyList())).thenReturn(new byte[] {1});

        byte[] octets = service.export(List.of("REFERENCE", "STATUS"), TOUT,
                new ExportLabels(Map.of("REFERENCE", "Reference"), Map.of("OPEN", "Open")),
                "Ecarts");

        assertThat(octets).containsExactly(1);
        ArgumentCaptor<List<String>> enTetes = ArgumentCaptor.captor();
        ArgumentCaptor<List<List<String>>> contenu = ArgumentCaptor.captor();
        verify(workbook).render(eq("Ecarts"), enTetes.capture(), contenu.capture());
        assertThat(enTetes.getValue()).containsExactly("Reference", "STATUS");
        assertThat(contenu.getValue()).singleElement()
                .asInstanceOf(InstanceOfAssertFactories.list(String.class))
                .containsExactly("NC-1", "Open");
    }

    @Test
    @DisplayName("LA SELECTION SE VERIFIE AVANT DE LIRE : on ne charge pas vingt mille ecarts pour rien")
    void selectionVerifieeAvantLecture() {
        assertThatThrownBy(() -> service.export(List.of(), TOUT, ExportLabels.none(), "F"))
                .isInstanceOf(ExportRefusedException.class);

        verifyNoInteractions(rows, workbook, tenants);
    }

    @Test
    @DisplayName("une colonne inconnue refuse avant toute lecture")
    void colonneInconnueAvantLecture() {
        assertThatThrownBy(() -> service.export(List.of("SALAIRE"), TOUT, ExportLabels.none(), "F"))
                .isInstanceOf(ExportRefusedException.class);

        verifyNoInteractions(rows, workbook);
    }

    @Test
    @DisplayName("ON DEMANDE UNE LIGNE DE PLUS QUE LA BORNE : c'est ce qui distingue pile de trop")
    void demandeUneLigneDePlus() {
        when(tenants.requireTenantId()).thenReturn(CLIENT);
        when(rows.rows(eq(CLIENT), eq(TOUT), anyInt())).thenReturn(List.of());
        when(workbook.render(anyString(), anyList(), anyList())).thenReturn(new byte[0]);

        service.export(List.of("REFERENCE"), TOUT, ExportLabels.none(), "F");

        verify(rows).rows(CLIENT, TOUT, ExportLimits.MAX_LIGNES + 1);
    }

    @Test
    @DisplayName("PILE LA BORNE PASSE : elle borne, elle n'ampute pas")
    void pileLaBornePasse() {
        when(tenants.requireTenantId()).thenReturn(CLIENT);
        when(rows.rows(eq(CLIENT), any(), anyInt())).thenReturn(lignes(ExportLimits.MAX_LIGNES));
        when(workbook.render(anyString(), anyList(), anyList())).thenReturn(new byte[] {7});

        assertThat(service.export(List.of("REFERENCE"), TOUT, ExportLabels.none(), "F"))
                .containsExactly(7);
    }

    @Test
    @DisplayName("AU-DELA, ON REFUSE PLUTOT QUE DE TRONQUER : un fichier ampute ne se voit pas")
    void auDelaDeLaBorneOnRefuse() {
        when(tenants.requireTenantId()).thenReturn(CLIENT);
        when(rows.rows(eq(CLIENT), any(), anyInt())).thenReturn(lignes(ExportLimits.MAX_LIGNES + 1));

        assertThatThrownBy(() -> service.export(List.of("REFERENCE"), TOUT, ExportLabels.none(), "F"))
                .isInstanceOf(ExportRefusedException.class)
                .hasMessage("Trop d'ecarts a extraire.");

        verify(workbook, never()).render(anyString(), anyList(), anyList());
    }

    @Test
    @DisplayName("le refus de volume nomme le geste : restreindre la liste")
    void refusDeVolumeInstructif() {
        when(tenants.requireTenantId()).thenReturn(CLIENT);
        when(rows.rows(eq(CLIENT), any(), anyInt())).thenReturn(lignes(ExportLimits.MAX_LIGNES + 1));

        assertThatThrownBy(() -> service.export(List.of("REFERENCE"), TOUT, ExportLabels.none(), "F"))
                .isInstanceOf(ExportRefusedException.class)
                .asInstanceOf(InstanceOfAssertFactories.throwable(ExportRefusedException.class))
                .extracting(ExportRefusedException::reasons)
                .asInstanceOf(InstanceOfAssertFactories.list(String.class))
                .singleElement(InstanceOfAssertFactories.STRING)
                .contains("Restreignez");
    }

    @Test
    @DisplayName("LE CLIENT VIENT DU PORT, jamais de la demande (CLAUDE.md 18.2 #2)")
    void clientDuJeton() {
        when(tenants.requireTenantId()).thenReturn(CLIENT);
        when(rows.rows(eq(CLIENT), any(), anyInt())).thenReturn(List.of());
        when(workbook.render(anyString(), anyList(), anyList())).thenReturn(new byte[0]);

        service.export(List.of("REFERENCE"), TOUT, ExportLabels.none(), "F");

        verify(tenants).requireTenantId();
        verify(rows).rows(eq(CLIENT), any(), anyInt());
    }
}
