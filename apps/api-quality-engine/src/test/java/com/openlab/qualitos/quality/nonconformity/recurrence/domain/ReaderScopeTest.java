package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** La portée du lecteur (ADR 0081), telle qu'elle traverse le rapprochement. */
class ReaderScopeTest {

    private static final UUID MOI = UUID.randomUUID();
    private static final UUID UN_AUTRE = UUID.randomUUID();

    @Test
    @DisplayName("sans restriction, le lecteur voit tous les écarts du client")
    void portéeOuverte() {
        ReaderScope portee = ReaderScope.all();

        assertThat(portee.restricted()).isFalse();
        assertThat(portee.onlyReporterId()).isNull();
        assertThat(portee.sees(UN_AUTRE)).isTrue();
        assertThat(portee.sees(null))
                .as("un écart importé n'a pas de déclarant, et reste visible de qui voit tout")
                .isTrue();
    }

    @Test
    @DisplayName("restreint, le lecteur ne voit que ce qu'il a déclaré")
    void porteeRestreinte() {
        ReaderScope portee = ReaderScope.onlyReportedBy(MOI);

        assertThat(portee.restricted()).isTrue();
        assertThat(portee.sees(MOI)).isTrue();
        assertThat(portee.sees(UN_AUTRE)).isFalse();
        assertThat(portee.sees(null))
                .as("un écart sans déclarant ne peut pas être le mien")
                .isFalse();
    }

    @Test
    @DisplayName("une restriction sans identifiant n'est pas une restriction")
    void restrictionSansIdentifiant() {
        assertThatThrownBy(() -> ReaderScope.onlyReportedBy(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
