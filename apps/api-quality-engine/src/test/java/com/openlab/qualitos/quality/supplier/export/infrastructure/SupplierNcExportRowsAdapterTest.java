package com.openlab.qualitos.quality.supplier.export.infrastructure;

import com.openlab.qualitos.quality.supplier.NonConformitySeverity;
import com.openlab.qualitos.quality.supplier.NonConformityStatus;
import com.openlab.qualitos.quality.supplier.SupplierDto;
import com.openlab.qualitos.quality.supplier.SupplierService;
import com.openlab.qualitos.quality.supplier.export.application.SupplierNcExportFilter;
import com.openlab.qualitos.quality.supplier.export.domain.SupplierNcExportRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * La lecture des ecarts fournisseurs a extraire.
 *
 * <p>Le point qui compte : cet adaptateur ne possede AUCUNE requete. Il
 * s'adresse a la liste elle-meme, donc le classeur herite de ses filtres, de
 * son client issu du jeton et de son tri. Une seconde specification ecrite ici
 * aurait diverge un jour, et c'est dans un fichier parti par courriel que
 * l'ecart se serait vu.
 */
class SupplierNcExportRowsAdapterTest {

    static final UUID CLIENT = UUID.randomUUID();
    static final Instant CREE = Instant.parse("2026-11-02T08:00:00Z");

    SupplierService suppliers;
    SupplierNcExportRowsAdapter adapter;

    @BeforeEach
    void setUp() {
        suppliers = mock(SupplierService.class);
        adapter = new SupplierNcExportRowsAdapter(suppliers);
    }

    private static SupplierDto.NonConformityResponse ecart(String reference) {
        return new SupplierDto.NonConformityResponse(
                UUID.randomUUID(), CLIENT, UUID.randomUUID(), "FRN-004", "Aciers du Nord",
                reference, "L-4471", "Jeu au montage.",
                NonConformitySeverity.MAJOR, NonConformityStatus.OPEN,
                LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 20), "Outil remplace.",
                "CAP-12", 240, null, null, true, false, 3L, CREE, CREE);
    }

    private void listeRend(SupplierDto.NonConformityResponse... ecarts) {
        when(suppliers.listAllNonConformities(any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(ecarts)));
    }

    @Test
    @DisplayName("CHAQUE CELLULE VIENT DU BON CHAMP, et les enumerations sortent en CODE BRUT")
    void traduitLigneAligne() {
        listeRend(ecart("Sup-NC-2026-0007"));

        List<SupplierNcExportRow> lignes = adapter.rows(CLIENT,
                new SupplierNcExportFilter(null, null, null), 100);

        assertThat(lignes).hasSize(1);
        SupplierNcExportRow l = lignes.get(0);
        assertThat(l.reference()).isEqualTo("Sup-NC-2026-0007");
        assertThat(l.supplierCode()).isEqualTo("FRN-004");
        assertThat(l.supplierName()).isEqualTo("Aciers du Nord");
        assertThat(l.lotReference()).isEqualTo("L-4471");
        assertThat(l.partNumber()).isEqualTo("CAP-12");
        assertThat(l.partQuantity()).isEqualTo(240);
        assertThat(l.description()).isEqualTo("Jeu au montage.");
        assertThat(l.severity()).isEqualTo("MAJOR");
        assertThat(l.status()).isEqualTo("OPEN");
        assertThat(l.detectedOn()).isEqualTo(LocalDate.of(2026, 11, 2));
        assertThat(l.resolvedOn()).isEqualTo(LocalDate.of(2026, 11, 20));
        assertThat(l.resolution()).isEqualTo("Outil remplace.");
        assertThat(l.eightDRequested()).isTrue();
        assertThat(l.eightDReceived()).isFalse();
        assertThat(l.documentCount()).isEqualTo(3L);
        assertThat(l.createdAt()).isEqualTo(CREE);
    }

    @Test
    @DisplayName("LES TROIS FILTRES PARTENT A LA LISTE : aucune seconde requete")
    void delegueLesFiltres() {
        listeRend();
        UUID fournisseur = UUID.randomUUID();

        adapter.rows(CLIENT, new SupplierNcExportFilter(fournisseur,
                NonConformityStatus.RESOLVED, NonConformitySeverity.CRITICAL), 50);

        verify(suppliers).listAllNonConformities(eq(fournisseur),
                eq(NonConformityStatus.RESOLVED), eq(NonConformitySeverity.CRITICAL), any());
    }

    @Test
    @DisplayName("LA LIMITE DEMANDEE est celle d'une seule page, la premiere")
    void demandeUneSeulePage() {
        listeRend();

        adapter.rows(CLIENT, new SupplierNcExportFilter(null, null, null), 777);

        ArgumentCaptor<Pageable> page = ArgumentCaptor.captor();
        verify(suppliers).listAllNonConformities(any(), any(), any(), page.capture());
        assertThat(page.getValue().getPageNumber()).isZero();
        assertThat(page.getValue().getPageSize()).isEqualTo(777);
    }

    @Test
    @DisplayName("un registre vide rend zero ligne, et non une ligne vide")
    void registreVide() {
        listeRend();

        assertThat(adapter.rows(CLIENT, new SupplierNcExportFilter(null, null, null), 100))
                .isEmpty();
    }

    @Test
    @DisplayName("plusieurs ecarts gardent l'ordre que la liste a rendu")
    void ordrePreserve() {
        listeRend(ecart("Sup-NC-0003"), ecart("Sup-NC-0002"), ecart("Sup-NC-0001"));

        assertThat(adapter.rows(CLIENT, new SupplierNcExportFilter(null, null, null), 100))
                .extracting(SupplierNcExportRow::reference)
                .containsExactly("Sup-NC-0003", "Sup-NC-0002", "Sup-NC-0001");
    }
}
