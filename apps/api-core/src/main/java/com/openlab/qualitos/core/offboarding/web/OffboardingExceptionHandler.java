package com.openlab.qualitos.core.offboarding.web;

import com.openlab.qualitos.core.offboarding.application.OffboardingNotFoundException;
import com.openlab.qualitos.core.offboarding.application.RemoteServiceException;
import com.openlab.qualitos.core.offboarding.application.SecondFactorRequiredException;
import com.openlab.qualitos.core.offboarding.domain.OffboardingStateException;
import com.openlab.qualitos.core.offboarding.domain.PurgeTooEarlyException;
import com.openlab.qualitos.core.offboarding.domain.TenantNameMismatchException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

/** Traduit les refus de la fin de contrat en ProblemDetail, avec un type que la console reconnaît. */
@RestControllerAdvice(assignableTypes = OffboardingController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class OffboardingExceptionHandler {

    private static ProblemDetail problem(HttpStatus status, String type, String title, String detail) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detail);
        p.setType(URI.create("https://qualitos.io/errors/" + type));
        p.setTitle(title);
        return p;
    }

    @ExceptionHandler(SecondFactorRequiredException.class)
    public ProblemDetail secondFactor(SecondFactorRequiredException ex) {
        ProblemDetail p = problem(HttpStatus.FORBIDDEN, "step-up-required", "Second Factor Required", ex.getMessage());
        p.setProperty("action", "effacer les données d'un client");
        return p;
    }

    @ExceptionHandler(PurgeTooEarlyException.class)
    public ProblemDetail tooEarly(PurgeTooEarlyException ex) {
        ProblemDetail p = problem(HttpStatus.CONFLICT, "offboarding-too-early", "Erasure Too Early", ex.getMessage());
        p.setProperty("purgeNotBefore", ex.notBefore().toString());
        return p;
    }

    @ExceptionHandler(TenantNameMismatchException.class)
    public ProblemDetail nameMismatch(TenantNameMismatchException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "offboarding-name-mismatch", "Client Name Mismatch",
                ex.getMessage());
    }

    @ExceptionHandler(OffboardingStateException.class)
    public ProblemDetail state(OffboardingStateException ex) {
        return problem(HttpStatus.CONFLICT, "offboarding-state", "Offboarding State Conflict", ex.getMessage());
    }

    @ExceptionHandler(OffboardingNotFoundException.class)
    public ProblemDetail notFound(OffboardingNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "offboarding-not-found", "Offboarding Not Found", ex.getMessage());
    }

    @ExceptionHandler(RemoteServiceException.class)
    public ProblemDetail remote(RemoteServiceException ex) {
        return problem(HttpStatus.BAD_GATEWAY, "offboarding-remote", "Remote Service Failure", ex.getMessage());
    }
}
