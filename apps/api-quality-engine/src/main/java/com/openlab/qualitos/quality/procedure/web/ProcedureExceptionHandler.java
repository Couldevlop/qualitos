package com.openlab.qualitos.quality.procedure.web;

import com.openlab.qualitos.quality.common.ProblemDetails;
import com.openlab.qualitos.quality.procedure.application.ProcedureAiOutputException;
import com.openlab.qualitos.quality.procedure.application.ProcedureDirectoryUnavailableException;
import com.openlab.qualitos.quality.procedure.application.ProcedureGenerationSaturatedException;
import com.openlab.qualitos.quality.procedure.application.ProcedureGenerationTenantBusyException;
import com.openlab.qualitos.quality.procedure.domain.GenerationAlreadyRunningException;
import com.openlab.qualitos.quality.procedure.domain.GenerationJobNotFoundException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureNotFoundException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureSignatureForbiddenException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStaleContentException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStateException;
import com.openlab.qualitos.quality.procedure.domain.ProcedureValidationException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Les refus du module, dits par le module lui-même. {@code @Order(HIGHEST_PRECEDENCE)} :
 * sans cette priorité, le filet du socle répondrait 500 à leur place.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class ProcedureExceptionHandler {

    @ExceptionHandler(ProcedureNotFoundException.class)
    public ProblemDetail notFound(ProcedureNotFoundException ex) {
        return ProblemDetails.of(HttpStatus.NOT_FOUND, ex.getMessage(), "procedure-not-found",
                "Procedure Not Found");
    }

    @ExceptionHandler(ProcedureValidationException.class)
    public ProblemDetail invalid(ProcedureValidationException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST, ex.getMessage(), "procedure-invalid",
                "Invalid Procedure");
    }

    @ExceptionHandler(ProcedureStateException.class)
    public ProblemDetail state(ProcedureStateException ex) {
        return ProblemDetails.of(HttpStatus.CONFLICT, ex.getMessage(), "procedure-invalid-state",
                "Invalid Procedure State");
    }

    /** Le document a changé depuis la lecture du signataire : il relit avant de signer. */
    @ExceptionHandler(ProcedureStaleContentException.class)
    public ProblemDetail stale(ProcedureStaleContentException ex) {
        return ProblemDetails.of(HttpStatus.CONFLICT, ex.getMessage(), "procedure-stale-content",
                "Procedure Content Changed");
    }

    @ExceptionHandler(ProcedureSignatureForbiddenException.class)
    public ProblemDetail forbidden(ProcedureSignatureForbiddenException ex) {
        return ProblemDetails.of(HttpStatus.FORBIDDEN, ex.getMessage(), "procedure-signature-forbidden",
                "Signature Forbidden");
    }

    /** La passerelle a répondu, mais pas ce qu'on lui demandait : passerelle défaillante (502). */
    @ExceptionHandler(ProcedureAiOutputException.class)
    public ProblemDetail aiOutput(ProcedureAiOutputException ex) {
        return ProblemDetails.of(HttpStatus.BAD_GATEWAY, ex.getMessage(), "procedure-ai-output",
                "Unusable AI Answer");
    }

    @ExceptionHandler(GenerationJobNotFoundException.class)
    public ProblemDetail generationNotFound(GenerationJobNotFoundException ex) {
        return ProblemDetails.of(HttpStatus.NOT_FOUND, ex.getMessage(), "procedure-generation-not-found",
                "Procedure Generation Not Found");
    }

    /** Une génération à la fois par demandeur. */
    @ExceptionHandler(GenerationAlreadyRunningException.class)
    public ProblemDetail generationRunning(GenerationAlreadyRunningException ex) {
        return ProblemDetails.of(HttpStatus.CONFLICT, ex.getMessage(), "procedure-generation-running",
                "Procedure Generation Already Running");
    }

    /** Le fil de fond est plein : rien n'est lancé. */
    @ExceptionHandler(ProcedureGenerationSaturatedException.class)
    public ProblemDetail generationSaturated(ProcedureGenerationSaturatedException ex) {
        return ProblemDetails.of(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), "procedure-generation-saturated",
                "Procedure Generation Saturated");
    }

    /** Le client occupe déjà toutes ses places au fil de fond : les autres clients n'en pâtissent pas. */
    @ExceptionHandler(ProcedureGenerationTenantBusyException.class)
    public ProblemDetail generationTenantBusy(ProcedureGenerationTenantBusyException ex) {
        return ProblemDetails.of(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage(), "procedure-generation-tenant-busy",
                "Procedure Generation Tenant Busy");
    }

    @ExceptionHandler(ProcedureDirectoryUnavailableException.class)
    public ProblemDetail directory(ProcedureDirectoryUnavailableException ex) {
        return ProblemDetails.of(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), "procedure-directory-unavailable",
                "Directory Unavailable");
    }
}
