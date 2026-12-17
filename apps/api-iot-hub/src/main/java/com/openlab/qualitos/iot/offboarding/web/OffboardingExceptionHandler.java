package com.openlab.qualitos.iot.offboarding.web;

import com.openlab.qualitos.iot.offboarding.application.OffboardingFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;

/**
 * Un export ou une purge qui n'aboutit pas répond 500 en le disant : l'appelant
 * (api-core) ne doit jamais prendre un échec pour un effacement accompli. La
 * cause technique reste au journal, pas dans la réponse.
 */
@RestControllerAdvice(assignableTypes = PlatformOffboardingController.class)
public class OffboardingExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(OffboardingExceptionHandler.class);

    @ExceptionHandler(OffboardingFailedException.class)
    public ProblemDetail handleFailed(OffboardingFailedException ex) {
        log.error("iot.offboarding.failed reason={}", ex.getMessage(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage());
        problem.setType(URI.create("https://qualitos.io/errors/offboarding-failed"));
        problem.setTitle("Offboarding Failed");
        return problem;
    }

    /** Même réponse que le moteur qualité : 403 et non 401, la session est valide, sa force ne l'est pas. */
    @ExceptionHandler(StepUpRequiredException.class)
    public ProblemDetail handleStepUpRequired(StepUpRequiredException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        problem.setType(URI.create("https://qualitos.io/errors/step-up-required"));
        problem.setTitle("Second Factor Required");
        problem.setProperty("action", ex.getAction());
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
