package com.openlab.qualitos.core.externalaccess.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** L'échéance d'un auditeur externe, sans contexte Spring (ADR 0159). */
class ExternalAccessDeadlineTest {

    private static final LocalDate AUJOURDHUI = LocalDate.parse("2026-12-12");
    private static final Instant FIN = Instant.parse("2027-01-01T00:00:00Z");

    @Test
    void laccesVautToutLeDernierJour() {
        assertThat(ExternalAccessDeadline.endOf(LocalDate.parse("2026-12-31"))).isEqualTo(FIN);
    }

    @Test
    void laDateEstExigeeEtNePeutPasEtrePassee() {
        Set<String> roles = Set.of("external_auditor");
        assertThatThrownBy(() -> ExternalAccessDeadline.resolve(roles, null, null, AUJOURDHUI))
                .isInstanceOf(ExternalAccessDeadlineException.class).hasMessageContaining("indiquez-la");
        assertThatThrownBy(() -> ExternalAccessDeadline.resolve(roles, AUJOURDHUI.minusDays(1), FIN, AUJOURDHUI))
                .isInstanceOf(ExternalAccessDeadlineException.class).hasMessageContaining("passée");
        // Le jour même est encore permis : l'accès vaut jusqu'à minuit.
        assertThat(ExternalAccessDeadline.resolve(roles, AUJOURDHUI, null, AUJOURDHUI))
                .contains(Instant.parse("2026-12-13T00:00:00Z"));
        assertThat(ExternalAccessDeadline.resolve(roles, LocalDate.parse("2026-12-31"), null, AUJOURDHUI))
                .contains(FIN);
    }

    @Test
    void sansNouvelleDateLEcheanceEnPlaceEstGardee() {
        assertThat(ExternalAccessDeadline.resolve(Set.of("external_auditor", "auditor"), null, FIN, AUJOURDHUI))
                .contains(FIN);
    }

    @Test
    void lesAutresRolesNOntPasDEcheance() {
        assertThat(ExternalAccessDeadline.resolve(Set.of("auditor"), LocalDate.parse("2026-12-31"), FIN, AUJOURDHUI))
                .isEmpty();
        assertThat(ExternalAccessDeadline.resolve(null, null, null, AUJOURDHUI)).isEmpty();
    }

    @Test
    void unJetonAuditeurExterneSansEcheanceIllisibleOuEchuEstRefuse() {
        List<String> roles = List.of("external_auditor");
        Instant avant = Instant.parse("2026-12-31T23:59:59Z");
        assertThat(ExternalAccessDeadline.refusal(roles, null, avant)).get().asString().contains("pas de date de fin");
        assertThat(ExternalAccessDeadline.refusal(roles, "  ", avant)).get().asString().contains("pas de date de fin");
        assertThat(ExternalAccessDeadline.refusal(roles, "31/12/2026", avant)).get().asString().contains("illisible");
        assertThat(ExternalAccessDeadline.refusal(roles, FIN.toString(), FIN)).get().asString().contains("pris fin");
        assertThat(ExternalAccessDeadline.refusal(roles, FIN.toString(), FIN.plusSeconds(1))).isPresent();
        assertThat(ExternalAccessDeadline.refusal(roles, " " + FIN + " ", avant)).isEmpty();
    }

    @Test
    void lesAutresJetonsPassent() {
        Instant apres = Instant.parse("2030-01-01T00:00:00Z");
        assertThat(ExternalAccessDeadline.refusal(List.of("auditor"), null, apres)).isEmpty();
        assertThat(ExternalAccessDeadline.refusal(null, null, apres)).isEmpty();
    }
}
