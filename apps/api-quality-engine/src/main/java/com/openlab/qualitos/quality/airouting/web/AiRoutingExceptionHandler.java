package com.openlab.qualitos.quality.airouting.web;

import com.openlab.qualitos.quality.common.ProblemDetails;
import com.openlab.qualitos.quality.airouting.application.AiKeyVaultUnavailableException;
import com.openlab.qualitos.quality.airouting.domain.AiProviderNotConfiguredException;
import com.openlab.qualitos.quality.airouting.domain.InvalidAiApiKeyException;
import com.openlab.qualitos.quality.airouting.domain.InvalidAiProviderException;
import com.openlab.qualitos.quality.airouting.domain.KeylessAiProviderException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;

/**
 * Les refus du module airouting, dits par le module lui-meme.
 *
 * <p>Ces gestionnaires vivaient dans {@code common/GlobalExceptionHandler}, qui
 * devait importer l exception de chaque module pour savoir quel statut lui
 * repondre. Le socle dependait ainsi de soixante-six modules, et tout module
 * neuf devait MODIFIER un fichier partage pour que ses refus sortent avec le bon
 * statut.
 *
 * <p>{@code @Order(HIGHEST_PRECEDENCE)} : Spring consulte les conseils dans
 * l ordre et retient le PREMIER qui possede un gestionnaire applicable. Le socle
 * garde un filet {@code @ExceptionHandler(Exception.class)} qui accepte tout ;
 * sans cette priorite, il repondrait 500 a la place de ce module.
 *
 * <p>La portee reste GLOBALE, sans {@code assignableTypes} : une exception de ce
 * module peut etre levee pendant une requete adressee a un autre module -- un
 * ecart qui ouvre un dossier CAPA, par exemple -- et elle doit garder son statut.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class AiRoutingExceptionHandler {

    @ExceptionHandler(InvalidAiProviderException.class)
    public ProblemDetail handleInvalidAiProvider(InvalidAiProviderException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST, ex.getMessage(),
                "ai-provider-invalid", "Invalid AI Provider");
    }


    @ExceptionHandler(AiProviderNotConfiguredException.class)
    public ProblemDetail handleAiProviderNotConfigured(AiProviderNotConfiguredException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
        problem.setType(URI.create("https://qualitos.io/errors/ai-provider-not-configured"));
        problem.setTitle("AI Provider Not Configured");
        problem.setProperty("provider", ex.provider().wireName());
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }

    /** Le message dit la forme attendue ; il ne cite jamais la valeur refusée (ADR 0169). */
    @ExceptionHandler(InvalidAiApiKeyException.class)
    public ProblemDetail handleInvalidAiApiKey(InvalidAiApiKeyException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST, ex.getMessage(),
                "ai-api-key-invalid", "Invalid AI API Key");
    }

    @ExceptionHandler(KeylessAiProviderException.class)
    public ProblemDetail handleKeylessAiProvider(KeylessAiProviderException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST, ex.getMessage(),
                "ai-provider-keyless", "AI Provider Takes No Key");
    }

    @ExceptionHandler(AiKeyVaultUnavailableException.class)
    public ProblemDetail handleAiKeyVaultUnavailable(AiKeyVaultUnavailableException ex) {
        return ProblemDetails.of(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(),
                "ai-key-vault-unavailable", "AI Key Vault Unavailable");
    }
}
