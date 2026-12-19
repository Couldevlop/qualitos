package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.ai.AiExceptionHandler;
import com.openlab.qualitos.quality.ai.guard.AiCircuitOpenException;
import com.openlab.qualitos.quality.ai.guard.AiPromptTooLargeException;
import com.openlab.qualitos.quality.ai.guard.AiQuotaExceededException;
import com.openlab.qualitos.quality.ai.guard.AiRateLimitExceededException;
import com.openlab.qualitos.quality.aigateway.AiGatewayException;
import com.openlab.qualitos.quality.aigateway.AiGatewayExceptionHandler;
import com.openlab.qualitos.quality.aigateway.AiRequestRejectedException;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiOutputException;
import com.openlab.qualitos.quality.procedure.application.ProcedureDirectoryUnavailableException;
import com.openlab.qualitos.quality.procedure.domain.GenerationFailure;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStateException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureValidationException;
import com.openlab.qualitos.quality.procedure.web.ProcedureExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;

import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Une génération de fond en échec dit ce qu'aurait dit l'appel synchrone : pour
 * chaque exception, le type, le statut et le message de la tâche sont ceux du
 * gestionnaire qui l'aurait traduite en réponse.
 */
class GenerationFailureAdapterTest {

    private final GenerationFailureAdapter adapter = new GenerationFailureAdapter();
    private final ProcedureExceptionHandler procedure = new ProcedureExceptionHandler();
    private final AiGatewayExceptionHandler gateway = new AiGatewayExceptionHandler();
    private final AiExceptionHandler guard = new AiExceptionHandler();

    private <E extends RuntimeException> void same(E e, Function<E, ProblemDetail> handler) {
        ProblemDetail expected = handler.apply(e);
        GenerationFailure f = adapter.describe(e);
        assertThat("https://qualitos.io/errors/" + f.type()).as(e.getClass().getSimpleName())
                .isEqualTo(expected.getType().toString());
        assertThat(f.status()).as(e.getClass().getSimpleName()).isEqualTo(expected.getStatus());
        assertThat(f.detail()).as(e.getClass().getSimpleName()).isEqualTo(expected.getDetail());
    }

    @Test
    void each_failure_has_the_type_status_and_message_of_its_handler() {
        same(new ProcedureAiOutputException("Réponse non exploitable."), procedure::aiOutput);
        same(new ProcedureValidationException("Critère inconnu."), procedure::invalid);
        same(new ProcedureStateException("Déjà terminée."), procedure::state);
        same(new ProcedureDirectoryUnavailableException("Annuaire muet.", null), procedure::directory);
        same(new AiGatewayException("ai-service indisponible"), gateway::handleAiGateway);
        same(new AiRequestRejectedException("Invite refusée.", null), gateway::handleAiRequestRejected);
        same(new AiPromptTooLargeException("Trop long."), guard::handleAiPromptTooLarge);
        same(new AiRateLimitExceededException("Trop de demandes.", 3), guard::handleAiRateLimit);
        same(new AiQuotaExceededException("Quota épuisé."), guard::handleAiQuota);
        same(new AiCircuitOpenException("Disjoncteur ouvert.", 30), guard::handleAiCircuitOpen);
    }

    @Test
    void an_unexpected_failure_shows_no_internal_message() {
        GenerationFailure f = adapter.describe(new IllegalStateException("jdbc:postgresql://interne/secret"));
        assertThat(f).isEqualTo(GenerationFailureAdapter.UNEXPECTED);
        assertThat(f.detail()).doesNotContain("jdbc", "secret");
    }
}
