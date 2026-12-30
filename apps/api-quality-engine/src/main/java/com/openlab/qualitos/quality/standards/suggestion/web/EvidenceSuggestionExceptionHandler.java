package com.openlab.qualitos.quality.standards.suggestion.web;

import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionNotFoundException;
import com.openlab.qualitos.quality.standards.suggestion.domain.SuggestionStateException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

/**
 * Les refus du module en RFC 7807, limités à ses contrôleurs. Les pannes de la
 * passerelle IA gardent le traitement global de leur propre gestionnaire.
 */
@RestControllerAdvice(assignableTypes = {EvidenceSuggestionController.class, RequirementProposalController.class,
        SharedClauseController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class EvidenceSuggestionExceptionHandler {

    @ExceptionHandler(SuggestionNotFoundException.class)
    public ProblemDetail notFound(SuggestionNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ex.getMessage(), "evidence-suggestion-not-found",
                "Evidence Suggestion Not Found");
    }

    @ExceptionHandler(SuggestionStateException.class)
    public ProblemDetail state(SuggestionStateException ex) {
        return problem(HttpStatus.CONFLICT, ex.getMessage(), "evidence-suggestion-invalid-state",
                "Invalid Evidence Suggestion State");
    }

    private static ProblemDetail problem(HttpStatus status, String detail, String type, String title) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detail);
        p.setType(URI.create("https://qualitos.io/errors/" + type));
        p.setTitle(title);
        return p;
    }
}
