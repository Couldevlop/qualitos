package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * L'invariant tient sur l'objet, et non sur l'écran : l'API est publique et la
 * file hors-ligne du mobile rejoue par le même chemin (§13.1).
 */
class NcRecurrenceDeclarationTest {

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final LocalDate FABRIQUE_LE = LocalDate.of(2026, 3, 17);

    @Test
    @DisplayName("une récidive reconnue sans date de fabrication est refusée")
    void dateExigeeDesQuUnEcartEstReconnu() {
        assertThatThrownBy(() -> new NcRecurrenceDeclaration(List.of(A), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("date de fabrication");
    }

    @Test
    @DisplayName("sans récidive reconnue, la date n'est pas exigée")
    void aucuneRecidiveAucuneDate() {
        NcRecurrenceDeclaration d = new NcRecurrenceDeclaration(List.of(), null);

        assertThat(d.declaresRecurrence()).isFalse();
        assertThat(d.previousNcIds()).isEmpty();
    }

    @Test
    @DisplayName("une liste absente vaut une liste vide")
    void listeNulleToleree() {
        assertThat(new NcRecurrenceDeclaration(null, null).previousNcIds()).isEmpty();
        assertThat(NcRecurrenceDeclaration.NONE.declaresRecurrence()).isFalse();
    }

    @Test
    @DisplayName("le même écart coché deux fois ne compte qu'une fois")
    void doublonsEcartes() {
        NcRecurrenceDeclaration d = new NcRecurrenceDeclaration(Arrays.asList(A, B, A), FABRIQUE_LE);

        assertThat(d.previousNcIds())
                .as("deux liens identiques feraient compter deux fois la même récidive")
                .containsExactly(A, B);
    }

    @Test
    @DisplayName("un identifiant nul dans la liste est refusé")
    void identifiantNulRefuse() {
        List<UUID> avecNul = new ArrayList<>();
        avecNul.add(A);
        avecNul.add(null);

        assertThatThrownBy(() -> new NcRecurrenceDeclaration(avecNul, FABRIQUE_LE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("identifiant");
    }

    @Test
    @DisplayName("au-delà de vingt écarts reconnus, ce n'est plus une reconnaissance")
    void borneSuperieure() {
        List<UUID> trop = IntStream.rangeClosed(0, NcRecurrenceDeclaration.MAX_LINKS)
                .mapToObj(i -> UUID.randomUUID()).toList();

        assertThatThrownBy(() -> new NcRecurrenceDeclaration(trop, FABRIQUE_LE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(String.valueOf(NcRecurrenceDeclaration.MAX_LINKS));
    }

    @Test
    @DisplayName("vingt écarts exactement passent : la borne est inclusive")
    void borneInclusive() {
        List<UUID> pile = IntStream.range(0, NcRecurrenceDeclaration.MAX_LINKS)
                .mapToObj(i -> UUID.randomUUID()).toList();

        assertThat(new NcRecurrenceDeclaration(pile, FABRIQUE_LE).previousNcIds())
                .hasSize(NcRecurrenceDeclaration.MAX_LINKS);
    }

    @Test
    @DisplayName("la liste rendue ne se modifie pas de l'extérieur")
    void listeImmuable() {
        NcRecurrenceDeclaration d = new NcRecurrenceDeclaration(List.of(A), FABRIQUE_LE);

        assertThatThrownBy(() -> d.previousNcIds().add(B))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("la date de fabrication est conservée telle quelle")
    void datePortee() {
        assertThat(new NcRecurrenceDeclaration(List.of(A), FABRIQUE_LE).manufacturedOn())
                .isEqualTo(FABRIQUE_LE);
    }
}
