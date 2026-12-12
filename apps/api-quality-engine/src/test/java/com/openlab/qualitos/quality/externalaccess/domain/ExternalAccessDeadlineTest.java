package com.openlab.qualitos.quality.externalaccess.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** L'échéance d'un auditeur externe lue par le moteur, sans contexte Spring (ADR 0159). */
class ExternalAccessDeadlineTest {

    private static final Instant FIN = Instant.parse("2027-01-01T00:00:00Z");

    @Test
    void unJetonAuditeurExterneSansEcheanceIllisibleOuEchuEstRefuse() {
        List<String> roles = List.of("external_auditor");
        Instant avant = Instant.parse("2026-12-31T23:59:59Z");
        assertThat(ExternalAccessDeadline.refusal(roles, null, avant)).get().asString().contains("pas de date de fin");
        assertThat(ExternalAccessDeadline.refusal(roles, " ", avant)).get().asString().contains("pas de date de fin");
        assertThat(ExternalAccessDeadline.refusal(roles, "31/12/2026", avant)).get().asString().contains("illisible");
        assertThat(ExternalAccessDeadline.refusal(roles, FIN.toString(), FIN)).get().asString().contains("pris fin");
        assertThat(ExternalAccessDeadline.refusal(roles, FIN.toString(), avant)).isEmpty();
    }

    @Test
    void lesAutresJetonsPassent() {
        Instant apres = Instant.parse("2030-01-01T00:00:00Z");
        assertThat(ExternalAccessDeadline.refusal(List.of("auditor"), null, apres)).isEmpty();
        assertThat(ExternalAccessDeadline.refusal(null, null, apres)).isEmpty();
    }
}
