package com.openlab.qualitos.quality.supplier.ncrecurrence.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Les QUATRE champs qui définissent « le même problème » chez un fournisseur. */
class SupplierRecurrenceLookupTest {

    private static final UUID FOURNISSEUR = UUID.randomUUID();

    @Test
    @DisplayName("les quatre critères sont exigés")
    void quatreCriteres() {
        assertThatThrownBy(() -> new SupplierRecurrenceLookup(null, "PRODUCT", "PRD-DIM", "PN-7"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("fournisseur");
        assertThatThrownBy(() -> new SupplierRecurrenceLookup(FOURNISSEUR, " ", "PRD-DIM", "PN-7"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("categorie");
        assertThatThrownBy(() -> new SupplierRecurrenceLookup(FOURNISSEUR, "PRODUCT", null, "PN-7"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("nature");
        assertThatThrownBy(() -> new SupplierRecurrenceLookup(FOURNISSEUR, "PRODUCT", "PRD-DIM", ""))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("piece");
    }

    @Test
    @DisplayName("un classement incomplet ne cherche rien, et ce n'est pas une erreur")
    void incompletRendNull() {
        assertThat(SupplierRecurrenceLookup.ofNullable(null, "PRODUCT", "PRD-DIM", "PN-7")).isNull();
        assertThat(SupplierRecurrenceLookup.ofNullable(FOURNISSEUR, null, "PRD-DIM", "PN-7")).isNull();
        assertThat(SupplierRecurrenceLookup.ofNullable(FOURNISSEUR, "PRODUCT", " ", "PN-7")).isNull();
        assertThat(SupplierRecurrenceLookup.ofNullable(FOURNISSEUR, "PRODUCT", "PRD-DIM", null)).isNull();
    }

    @Test
    @DisplayName("les quatre posés, le classement est complet et les blancs tombent")
    void completEtNettoye() {
        SupplierRecurrenceLookup l = SupplierRecurrenceLookup.ofNullable(
                FOURNISSEUR, " PRODUCT ", " PRD-DIM ", " PN-7781-A ");

        assertThat(l).isNotNull();
        assertThat(l.supplierId()).isEqualTo(FOURNISSEUR);
        assertThat(l.category()).isEqualTo("PRODUCT");
        assertThat(l.natureCode()).isEqualTo("PRD-DIM");
        assertThat(l.partNumber())
                .as("une reference de piece collee avec un espace ne doit pas manquer son jumeau")
                .isEqualTo("PN-7781-A");
    }
}
