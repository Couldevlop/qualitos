package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SimilarityCriteriaTest {

    private static final UUID PRODUIT = UUID.randomUUID();

    @Test
    @DisplayName("les trois criteres reunis forment une recherche")
    void lesTroisCriteresFormentUneRecherche() {
        Optional<SimilarityCriteria> c = SimilarityCriteria.from("PRODUCT", "SURFACE_DEFECT", PRODUIT);

        assertThat(c).isPresent();
        assertThat(c.get().category()).isEqualTo("PRODUCT");
        assertThat(c.get().subcategoryCode()).isEqualTo("SURFACE_DEFECT");
        assertThat(c.get().productId()).isEqualTo(PRODUIT);
    }

    @Test
    @DisplayName("sans produit, il n'y a rien a chercher : un formulaire en cours n'est pas une erreur")
    void sansProduitRienAChercher() {
        assertThat(SimilarityCriteria.from("PRODUCT", "SURFACE_DEFECT", null)).isEmpty();
    }

    @Test
    @DisplayName("sans categorie ni nature, il n'y a rien a chercher")
    void sansCategorieNiNatureRienAChercher() {
        assertThat(SimilarityCriteria.from(null, "SURFACE_DEFECT", PRODUIT)).isEmpty();
        assertThat(SimilarityCriteria.from("PRODUCT", null, PRODUIT)).isEmpty();
        assertThat(SimilarityCriteria.from("  ", "SURFACE_DEFECT", PRODUIT)).isEmpty();
        assertThat(SimilarityCriteria.from("PRODUCT", "  ", PRODUIT)).isEmpty();
    }

    @Test
    @DisplayName("les criteres se nettoient de leurs espaces")
    void lesCriteresSeNettoient() {
        SimilarityCriteria c = SimilarityCriteria.from(" PRODUCT ", " SURFACE_DEFECT ", PRODUIT).orElseThrow();

        assertThat(c.category()).isEqualTo("PRODUCT");
        assertThat(c.subcategoryCode()).isEqualTo("SURFACE_DEFECT");
    }
}
