package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le classement qui définit « le même problème » au moment de la saisie. */
class RecurrenceLookupTest {

    private static final UUID PRODUIT = UUID.randomUUID();

    @Test
    @DisplayName("les trois critères sont exigés")
    void troisCriteres() {
        assertThatThrownBy(() -> new RecurrenceLookup(null, "DIM", PRODUIT))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("categorie");
        assertThatThrownBy(() -> new RecurrenceLookup("PRODUCT", "  ", PRODUIT))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("nature");
        assertThatThrownBy(() -> new RecurrenceLookup("PRODUCT", "DIM", null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("produit");
    }

    @Test
    @DisplayName("un classement incomplet ne cherche rien, et ce n'est pas une erreur")
    void incompletRendNull() {
        assertThat(RecurrenceLookup.ofNullable(null, "DIM", PRODUIT)).isNull();
        assertThat(RecurrenceLookup.ofNullable("PRODUCT", null, PRODUIT)).isNull();
        assertThat(RecurrenceLookup.ofNullable("PRODUCT", "DIM", null)).isNull();
        assertThat(RecurrenceLookup.ofNullable("", "DIM", PRODUIT)).isNull();
        assertThat(RecurrenceLookup.ofNullable("PRODUCT", " ", PRODUIT)).isNull();
    }

    @Test
    @DisplayName("les trois posés, le classement est complet")
    void completConstruit() {
        RecurrenceLookup l = RecurrenceLookup.ofNullable("PRODUCT", "DIM", PRODUIT);

        assertThat(l).isNotNull();
        assertThat(l.category()).isEqualTo("PRODUCT");
        assertThat(l.natureCode()).isEqualTo("DIM");
        assertThat(l.productId()).isEqualTo(PRODUIT);
    }
}
