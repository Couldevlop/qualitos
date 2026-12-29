package com.openlab.qualitos.quality.standards.normimport.web;

import com.openlab.qualitos.quality.common.ProblemDetails;
import com.openlab.qualitos.quality.standards.normimport.application.InvalidNormException;
import com.openlab.qualitos.quality.standards.normimport.application.RightsNotConfirmedException;
import com.openlab.qualitos.quality.standards.normimport.application.UnreadableWorkbookException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Les refus de l'import en RFC 7807, limités à son contrôleur. */
@RestControllerAdvice(assignableTypes = NormImportController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class NormImportExceptionHandler {

    @ExceptionHandler(UnreadableWorkbookException.class)
    public ProblemDetail unreadable(UnreadableWorkbookException ex) {
        return ProblemDetails.of(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(),
                "norm-import-unreadable", "Unreadable Workbook");
    }

    @ExceptionHandler(RightsNotConfirmedException.class)
    public ProblemDetail rights(RightsNotConfirmedException ex) {
        return ProblemDetails.of(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(),
                "norm-import-rights-not-confirmed", "Rights Not Confirmed");
    }

    @ExceptionHandler(InvalidNormException.class)
    public ProblemDetail invalid(InvalidNormException ex) {
        ProblemDetail problem = ProblemDetails.of(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(),
                "norm-import-invalid", "Invalid Norm Workbook");
        problem.setProperty("issues", ex.issues());
        return problem;
    }
}
