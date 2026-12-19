package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.ai.guard.AiCircuitOpenException;
import com.openlab.qualitos.quality.ai.guard.AiPromptTooLargeException;
import com.openlab.qualitos.quality.ai.guard.AiQuotaExceededException;
import com.openlab.qualitos.quality.ai.guard.AiRateLimitExceededException;
import com.openlab.qualitos.quality.aigateway.AiGatewayException;
import com.openlab.qualitos.quality.aigateway.AiRequestRejectedException;
import com.openlab.qualitos.quality.procedure.application.GenerationFailures;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiOutputException;
import com.openlab.qualitos.quality.procedure.application.ProcedureDirectoryUnavailableException;
import com.openlab.qualitos.quality.procedure.domain.GenerationFailure;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStateException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Le refus qu'aurait rendu l'appel synchrone, pour chaque échec d'une génération de
 * fond : même type de problème, même statut et même message que les gestionnaires du
 * module, de la passerelle IA et de ses garde-fous. Un test le vérifie exception par
 * exception.
 *
 * <p>Une exception imprévue reçoit un type générique et un message fixe : son message
 * interne n'est jamais montré.
 */
public class GenerationFailureAdapter implements GenerationFailures {

    static final GenerationFailure UNEXPECTED = new GenerationFailure("procedure-generation-failed", 500,
            "La rédaction par l'IA a échoué. Réessayez, ou utilisez le modèle local.");

    private static final Logger log = LoggerFactory.getLogger(GenerationFailureAdapter.class);

    @Override
    public GenerationFailure describe(RuntimeException e) {
        String m = e.getMessage();
        if (e instanceof ProcedureAiOutputException) {
            return new GenerationFailure("procedure-ai-output", 502, m);
        }
        if (e instanceof ProcedureValidationException) {
            return new GenerationFailure("procedure-invalid", 400, m);
        }
        if (e instanceof ProcedureStateException) {
            return new GenerationFailure("procedure-invalid-state", 409, m);
        }
        if (e instanceof ProcedureDirectoryUnavailableException) {
            return new GenerationFailure("procedure-directory-unavailable", 503, m);
        }
        if (e instanceof AiGatewayException) {
            return new GenerationFailure("ai-gateway-unavailable", 502, m);
        }
        if (e instanceof AiRequestRejectedException) {
            return new GenerationFailure("ai-request-rejected", 422, m);
        }
        if (e instanceof AiPromptTooLargeException) {
            return new GenerationFailure("ai-prompt-too-large", 413, m);
        }
        if (e instanceof AiRateLimitExceededException) {
            return new GenerationFailure("ai-rate-limit-exceeded", 429, m);
        }
        if (e instanceof AiQuotaExceededException) {
            return new GenerationFailure("ai-quota-exceeded", 429, m);
        }
        if (e instanceof AiCircuitOpenException) {
            return new GenerationFailure("ai-circuit-open", 503, m);
        }
        log.warn("Génération de procédure en échec imprévu ({})", e.getClass().getSimpleName());
        return UNEXPECTED;
    }
}
