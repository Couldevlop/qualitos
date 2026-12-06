package com.openlab.qualitos.quality.nonconformity.recurrence.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Ce qu'on présente au lecteur pour qu'il reconnaisse — ou écarte — un écart. */
class SimilarNcTest {

    @Test
    @DisplayName("un écart proposé porte toujours un identifiant")
    void identifiantExige() {
        assertThatThrownBy(() -> new SimilarNc(null, "Ext-NC-2026-0003",
                "Cote hors tolérance", "MAJOR", Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("le titre accompagne la référence : c'est lui qui se relit")
    void titrePorte() {
        UUID id = UUID.randomUUID();

        SimilarNc nc = new SimilarNc(id, "Ext-NC-2026-0003", "Cote hors tolérance",
                "MAJOR", Instant.EPOCH);

        assertThat(nc.id()).isEqualTo(id);
        assertThat(nc.title()).isEqualTo("Cote hors tolérance");
        assertThat(nc.reference()).isEqualTo("Ext-NC-2026-0003");
        assertThat(nc.severity()).isEqualTo("MAJOR");
        assertThat(nc.detectedAt()).isEqualTo(Instant.EPOCH);
    }
}
