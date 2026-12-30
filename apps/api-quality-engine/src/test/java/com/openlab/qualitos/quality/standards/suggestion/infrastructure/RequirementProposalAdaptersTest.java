package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.aigateway.AiGatewayClient;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts.Requirement;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RequirementProposalAdaptersTest {

    @Test
    void chaque_exigence_part_avec_le_titre_de_sa_clause_et_une_cle_inconnue_est_ecartee() {
        Requirement trace = new Requirement(UUID.randomUUID(), "8.5.2", "Production", "Identifier les éléments");
        AiGatewayClient gateway = mock(AiGatewayClient.class);
        when(gateway.rankRequirements("Traçabilité. Objet",
                Map.of(trace.id().toString(), "Production. Identifier les éléments"), 3))
                .thenReturn(List.of("inconnue", trace.id().toString()));

        assertThat(new AiGatewayRequirementRanker(gateway).closest("Traçabilité. Objet", List.of(trace), 3))
                .containsExactly(trace.id());
    }

    @Test
    void le_rapprochement_ecarte_une_norme_ou_une_exigence_qu_on_n_a_pas_donnee() {
        Requirement own = new Requirement(UUID.randomUUID(), "7.2", "Compétences", "Déterminer");
        Requirement other = new Requirement(UUID.randomUUID(), "7.2", "Compétences", "Assurer");
        UUID ems = UUID.randomUUID();
        UUID ohs = UUID.randomUUID();
        AiGatewayClient gateway = mock(AiGatewayClient.class);
        when(gateway.matchRequirement(own.id().toString(), Map.of(own.id().toString(), "Compétences. Déterminer"),
                Map.of(ems.toString(), Map.of(other.id().toString(), "Compétences. Assurer"),
                        ohs.toString(), Map.of(own.id().toString(), "Compétences. Déterminer"))))
                .thenReturn(Map.of(ems.toString(), other.id().toString(), ohs.toString(), "inventée",
                        "inconnue", other.id().toString()));

        assertThat(new AiGatewayReciprocalMatcher(gateway).match(own.id(), List.of(own),
                Map.of(ems, List.of(other), ohs, List.of(own)))).isEqualTo(Map.of(ems, other.id()));
    }

    @Test
    void un_fichier_texte_se_lit_et_une_image_ou_un_texte_vide_ne_donnent_rien() {
        UploadedFileTextReader reader = new UploadedFileTextReader();

        assertThat(reader.read("text/plain", "Procédure".getBytes(StandardCharsets.UTF_8)))
                .contains(List.of("Procédure"));
        assertThat(reader.read("text/plain", "  \n ".getBytes(StandardCharsets.UTF_8))).isEmpty();
        assertThat(reader.read("image/png", new byte[]{1, 2})).isEmpty();
    }

    @Test
    void le_texte_demesure_d_une_exigence_est_coupe() {
        Requirement longue = new Requirement(UUID.randomUUID(), "1", "C", "x".repeat(5_000));
        AiGatewayClient gateway = mock(AiGatewayClient.class);
        String sent = "C. " + "x".repeat(AiGatewayRequirementRanker.MAX_TEXT - 3);
        when(gateway.rankRequirements("T", Map.of(longue.id().toString(), sent), 3))
                .thenReturn(List.of(longue.id().toString()));

        assertThat(new AiGatewayRequirementRanker(gateway).closest("T", List.of(longue), 3))
                .containsExactly(longue.id());
    }
}
