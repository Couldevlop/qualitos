package com.openlab.qualitos.quality.capa.recurrencemeasure.web;

import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureNotFoundException;
import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceMeasureValidationException;
import com.openlab.qualitos.quality.common.ProblemDetails;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Les refus de cet écran, dits en clair : un verdict repoussé doit s'expliquer. */
@RestControllerAdvice(assignableTypes = RecurrenceMeasureController.class)
public class RecurrenceMeasureExceptionHandler {

    @ExceptionHandler(RecurrenceMeasureValidationException.class)
    public ProblemDetail handleValidation(RecurrenceMeasureValidationException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST, ex.getMessage(),
                "recurrence-measure-invalid", "Invalid Recurrence Measure Answer");
    }

    @ExceptionHandler(RecurrenceMeasureNotFoundException.class)
    public ProblemDetail handleNotFound(RecurrenceMeasureNotFoundException ex) {
        return ProblemDetails.of(HttpStatus.NOT_FOUND, ex.getMessage(),
                "recurrence-measure-not-found", "CAPA Not In Recurrence Measure");
    }
}
