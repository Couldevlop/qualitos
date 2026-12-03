package com.openlab.qualitos.quality.nonconformity.export.infrastructure;

import com.openlab.qualitos.quality.nonconformity.NcCategory;
import com.openlab.qualitos.quality.nonconformity.NcDto;
import com.openlab.qualitos.quality.nonconformity.NcOrigin;
import com.openlab.qualitos.quality.nonconformity.NcService;
import com.openlab.qualitos.quality.nonconformity.NcSeverity;
import com.openlab.qualitos.quality.nonconformity.NcStatus;
import com.openlab.qualitos.quality.nonconformity.export.application.NcExportFilter;
import com.openlab.qualitos.quality.nonconformity.export.domain.NcExportRow;
import com.openlab.qualitos.quality.nonconformity.subcategory.NcSubcategoryCatalog;
import com.openlab.qualitos.quality.product.domain.Product;
import com.openlab.qualitos.quality.product.domain.ProductLookup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * La lecture des écarts à extraire.
 *
 * <p>Le point qui compte : cet adaptateur ne possède AUCUNE requête. Il
 * s'adresse à la liste elle-même, donc le classeur hérite de ses filtres, de
 * son client issu du jeton et de sa portée de lecture (ADR 0081). Une seconde
 * spécification écrite ici aurait divergé un jour, et c'est dans un fichier
 * parti par courriel que l'écart se serait vu.
 *
 * <p>Second point : les énumérations sortent EN CODE BRUT. C'est le demandeur
 * qui fournit les mots, parce que lui seul sait dans quelle langue il lit.
 */
class NcExportRowsAdapterTest {

    static final UUID TENANT = UUID.randomUUID();
    static final Instant DETECTE = Instant.parse("2026-11-02T07:30:00Z");
    static final Instant RESOLU = Instant.parse("2026-11-20T15:00:00Z");
    static final Instant CLOS = Instant.parse("2026-11-28T09:00:00Z");
    static final Instant CREE = Instant.parse("2026-11-02T08:00:00Z");

    NcService nonConformities;
    NcSubcategoryCatalog subcategories;
    ProductLookup products;
    NcExportRowsAdapter adapter;

    @BeforeEach
    void setUp() {
        nonConformities = mock(NcService.class);
        subcategories = mock(NcSubcategoryCatalog.class);
        products = mock(ProductLookup.class);
        adapter = new NcExportRowsAdapter(nonConformities, subcategories, products);
        when(subcategories.resolve(anyString(), any())).thenReturn("Hors tolérance");
    }

    private static Product produit(String code, String designation) {
        return Product.create(TENANT, code, designation, UUID.randomUUID(), CREE);
    }

    /** Un écart complet, pour vérifier que chaque cellule vient du bon champ. */
    private static NcDto.Response ecart(String reference, UUID productId) {
        return new NcDto.Response(
                UUID.randomUUID() /* id */, TENANT /* tenantId */, reference /* reference */,
                "Jeu au montage" /* title */, "Le capot force a la fermeture." /* description */, NcCategory.PRODUCT /* category */,
                "DIM-TOL" /* subcategoryCode */, NcSeverity.MAJOR /* severity */, NcStatus.RESOLVED /* status */,
                NcOrigin.EXTERNAL /* origin */, DETECTE /* detectedAt */, null /* zone */,
                null /* geoLat */, null /* geoLng */, null /* photoUrls */,
                null /* reporterId */, "Awa Traore" /* reporterName */, productId /* productId */,
                "Renault" /* customerName */, "L-4471" /* batchNumber */, null /* fmeaItemId */,
                null /* capaCaseId */, null /* pdcaCycleId */, null /* dmaicProjectId */,
                "Outil use." /* rootCause */, null /* resolutionNote */, RESOLU /* resolvedAt */,
                CLOS /* closedAt */, null /* rejectionReason */, null /* rejectedAt */,
                null /* reopenedAt */, null /* reopenReason */, null /* sentBackAt */,
                null /* sentBackReason */, null /* sentBackById */, null /* sentBackByName */,
                null /* resolvedById */, null /* resolvedByName */, null /* closedById */,
                null /* closedByName */, null /* validatorId */, null /* validatorName */,
                null /* pfmeaImpacted */, null /* controlPlanImpacted */, null /* pfmeaUpdated */,
                null /* controlPlanUpdated */, CREE /* createdAt */, CREE /* updatedAt */,
                List.of() /* teamMembers */, List.of() /* blockers */, List.of() /* capaCases */,
                null /* causeAnalysisComment */, null);
    }

    private void listeRend(NcDto.Response... ecarts) {
        when(nonConformities.findAll(anyList(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(ecarts)));
    }

    @Test
    @DisplayName("CHAQUE CELLULE VIENT DU BON CHAMP, et les enumerations sortent en CODE BRUT")
    void traduitLigneAligne() {
        UUID produitId = UUID.randomUUID();
        listeRend(ecart("Ext-NC-2026-0007", produitId));
        when(products.findById(produitId)).thenReturn(Optional.of(produit("CAP-12", "Capot avant")));

        List<NcExportRow> lignes = adapter.rows(TENANT, new NcExportFilter(
                NcOrigin.EXTERNAL, null, null, null, null, null, null), 100);

        assertThat(lignes).hasSize(1);
        NcExportRow ligne = lignes.get(0);
        assertThat(ligne.reference()).isEqualTo("Ext-NC-2026-0007");
        assertThat(ligne.title()).isEqualTo("Jeu au montage");
        assertThat(ligne.customerName()).isEqualTo("Renault");
        // Les codes, PAS les libelles : c'est le demandeur qui fournit les mots.
        assertThat(ligne.category()).isEqualTo("PRODUCT");
        assertThat(ligne.severity()).isEqualTo("MAJOR");
        assertThat(ligne.status()).isEqualTo("RESOLVED");
        assertThat(ligne.origin()).isEqualTo("EXTERNAL");
        // La nature, elle, est DEJA resolue : son libelle vient du catalogue du
        // client (ADR 0103), et aucune table de traduction ne le porte.
        assertThat(ligne.subcategory()).isEqualTo("Hors tolérance");
        assertThat(ligne.product()).isEqualTo("CAP-12 — Capot avant");
        assertThat(ligne.batchNumber()).isEqualTo("L-4471");
        assertThat(ligne.reporterName()).isEqualTo("Awa Traore");
        assertThat(ligne.detectedAt()).isEqualTo(DETECTE);
        assertThat(ligne.createdAt()).isEqualTo(CREE);
        assertThat(ligne.rootCause()).isEqualTo("Outil use.");
        assertThat(ligne.resolvedAt()).isEqualTo(RESOLU);
        assertThat(ligne.closedAt()).isEqualTo(CLOS);
    }

    @Test
    @DisplayName("LES FILTRES PARTENT A LA LISTE : aucune seconde requete, donc la meme portee")
    void delegueLesFiltresALaListe() {
        listeRend();
        UUID produitFiltre = UUID.randomUUID();

        adapter.rows(TENANT, new NcExportFilter(NcOrigin.EXTERNAL, List.of(NcStatus.OPEN),
                NcSeverity.CRITICAL, NcCategory.PROCESS, "DIM-TOL", produitFiltre, "capot"), 50);

        verify(nonConformities).findAll(eq(List.of(NcStatus.OPEN)), eq(NcSeverity.CRITICAL),
                eq(NcCategory.PROCESS), eq("DIM-TOL"), eq(NcOrigin.EXTERNAL), eq(produitFiltre),
                eq("capot"), any());
    }

    @Test
    @DisplayName("LA LIMITE ET L'ORDRE DU REGISTRE sont ceux demandes : une page, la plus recente d'abord")
    void demandeUneSeulePageOrdonnee() {
        listeRend();

        adapter.rows(TENANT, new NcExportFilter(null, null, null, null, null, null, null), 777);

        ArgumentCaptor<Pageable> page = ArgumentCaptor.captor();
        verify(nonConformities).findAll(anyList(), any(), any(), any(), any(), any(), any(),
                page.capture());
        assertThat(page.getValue().getPageNumber()).isZero();
        assertThat(page.getValue().getPageSize()).isEqualTo(777);
        assertThat(page.getValue().getSort().getOrderFor("createdAt"))
                .isNotNull()
                .extracting(Sort.Order::getDirection).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    @DisplayName("UNE SEULE RESOLUTION PAR PRODUIT : trois ecarts du meme produit, une lecture")
    void neResoutQuUneFoisParProduit() {
        UUID produitId = UUID.randomUUID();
        listeRend(ecart("Ext-NC-0001", produitId), ecart("Ext-NC-0002", produitId),
                ecart("Ext-NC-0003", produitId));
        when(products.findById(produitId)).thenReturn(Optional.of(produit("CAP-12", "Capot avant")));

        List<NcExportRow> lignes = adapter.rows(TENANT, new NcExportFilter(
                null, null, null, null, null, null, null), 100);

        verify(products, times(1)).findById(produitId);
        assertThat(lignes).extracting(NcExportRow::product)
                .containsOnly("CAP-12 — Capot avant");
    }

    @Test
    @DisplayName("UN PRODUIT SUPPRIME DEPUIS laisse la cellule vide, jamais un identifiant technique")
    void produitIntrouvable() {
        UUID produitId = UUID.randomUUID();
        listeRend(ecart("Ext-NC-0001", produitId));
        when(products.findById(produitId)).thenReturn(Optional.empty());

        List<NcExportRow> lignes = adapter.rows(TENANT, new NcExportFilter(
                null, null, null, null, null, null, null), 100);

        assertThat(lignes.get(0).product()).isNull();
    }

    @Test
    @DisplayName("un ecart sans produit ne declenche aucune lecture de produit")
    void sansProduit() {
        listeRend(ecart("Ext-NC-0001", null));

        List<NcExportRow> lignes = adapter.rows(TENANT, new NcExportFilter(
                null, null, null, null, null, null, null), 100);

        assertThat(lignes.get(0).product()).isNull();
        verify(products, times(0)).findById(any());
    }

    @Test
    @DisplayName("UN PRODUIT NE PEUT PAS ETRE SANS DESIGNATION : l'agregat la refuse a la construction")
    void laDesignationEstGarantie() {
        // C'est pourquoi l'adaptateur n'ecrit AUCUN repli sur le vide : un repli
        // serait du code qu'aucun appel ne peut atteindre.
        assertThatThrownBy(() -> produit("CAP-12", "   "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("un registre vide rend zero ligne, et non une ligne vide")
    void registreVide() {
        listeRend();

        assertThat(adapter.rows(TENANT, new NcExportFilter(
                null, null, null, null, null, null, null), 100)).isEmpty();
    }
}
