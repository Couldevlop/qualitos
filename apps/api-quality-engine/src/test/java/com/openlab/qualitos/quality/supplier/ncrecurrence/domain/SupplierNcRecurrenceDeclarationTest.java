package com.openlab.qualitos.quality.supplier.ncrecurrence.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Ce que le lecteur a reconnu, et ce qu'on refuse d'enregistrer. */
class SupplierNcRecurrenceDeclarationTest {

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();

    @Test
    @DisplayName("aucune récidive reconnue : rien n'est déclaré")
    void aucuneRecidive() {
        assertThat(new SupplierNcRecurrenceDeclaration(List.of()).declaresRecurrence()).isFalse();
        assertThat(new SupplierNcRecurrenceDeclaration(null).previousNcIds()).isEmpty();
        assertThat(SupplierNcRecurrenceDeclaration.NONE.declaresRecurrence()).isFalse();
    }

    @Test
    @DisplayName("le même écart coché deux fois ne compte qu'une fois")
    void doublonsEcartes() {
        assertThat(new SupplierNcRecurrenceDeclaration(Arrays.asList(A, B, A)).previousNcIds())
                .as("deux liens identiques feraient compter deux fois la meme recidive")
                .containsExactly(A, B);
    }

    @Test
    @DisplayName("un identifiant nul dans la liste est refusé")
    void identifiantNulRefuse() {
        List<UUID> avecNul = new ArrayList<>();
        avecNul.add(A);
        avecNul.add(null);

        assertThatThrownBy(() -> new SupplierNcRecurrenceDeclaration(avecNul))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("au-delà de vingt écarts reconnus, ce n'est plus une reconnaissance")
    void borneSuperieure() {
        List<UUID> trop = IntStream.rangeClosed(0, SupplierNcRecurrenceDeclaration.MAX_LINKS)
                .mapToObj(i -> UUID.randomUUID()).toList();

        assertThatThrownBy(() -> new SupplierNcRecurrenceDeclaration(trop))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("la liste rendue ne se modifie pas de l'extérieur")
    void listeImmuable() {
        SupplierNcRecurrenceDeclaration d = new SupplierNcRecurrenceDeclaration(List.of(A));

        assertThatThrownBy(() -> d.previousNcIds().add(B))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
