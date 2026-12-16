package com.openlab.qualitos.quality.offboarding.web;

import com.openlab.qualitos.quality.offboarding.domain.OffboardingStateException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

/** Traduit les refus de la fin de contrat en ProblemDetail. */
@RestControllerAdvice(assignableTypes = PlatformOffboardingController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class OffboardingExceptionHandler {

    @ExceptionHandler(OffboardingStateException.class)
    public ProblemDetail state(OffboardingStateException ex) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        p.setType(URI.create("https://qualitos.io/errors/offboarding-state"));
        p.setTitle("Offboarding State Conflict");
        return p;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail invalid(IllegalArgumentException ex) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        p.setTitle("Invalid Offboarding Request");
        return p;
    }
}
