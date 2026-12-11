package com.openlab.qualitos.core.delegation.web;

import com.openlab.qualitos.core.delegation.domain.DelegatedSessionEndedException;
import com.openlab.qualitos.core.delegation.domain.DelegatedSessionNotFoundException;
import com.openlab.qualitos.core.delegation.domain.DelegationRefusedException;
import com.openlab.qualitos.core.delegation.domain.DelegationUnavailableException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;

/** Les refus de la délégation, chacun avec son statut et sa raison. */
@RestControllerAdvice(assignableTypes = {
        PartnerSessionController.class,
        TenantDelegationController.class,
        DelegationIntrospectionController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DelegationExceptionHandler {

    @ExceptionHandler(DelegationRefusedException.class)
    public ProblemDetail refused(DelegationRefusedException ex) {
        return problem(HttpStatus.FORBIDDEN, "delegation-refused", "Delegation Refused", ex.getMessage());
    }

    @ExceptionHandler(DelegatedSessionNotFoundException.class)
    public ProblemDetail notFound(DelegatedSessionNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "delegated-session-not-found",
                "Delegated Session Not Found", ex.getMessage());
    }

    @ExceptionHandler(DelegatedSessionEndedException.class)
    public ProblemDetail ended(DelegatedSessionEndedException ex) {
        return problem(HttpStatus.CONFLICT, "delegated-session-ended",
                "Delegated Session Ended", ex.getMessage());
    }

    @ExceptionHandler(DelegationUnavailableException.class)
    public ProblemDetail unavailable(DelegationUnavailableException ex) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "delegation-unavailable",
                "Delegation Unavailable", ex.getMessage());
    }

    static ProblemDetail problem(HttpStatus status, String type, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("https://qualitos.io/errors/" + type));
        problem.setTitle(title);
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
