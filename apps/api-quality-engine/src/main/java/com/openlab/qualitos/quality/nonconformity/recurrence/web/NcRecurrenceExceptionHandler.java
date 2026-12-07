package com.openlab.qualitos.quality.nonconformity.recurrence.web;

import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceNotFoundException;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceValidationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Les refus du module, traduits en réponses qui disent pourquoi. */
@RestControllerAdvice(assignableTypes = NcRecurrenceController.class)
public class NcRecurrenceExceptionHandler {

    @ExceptionHandler(NcRecurrenceNotFoundException.class)
    public ProblemDetail introuvable(NcRecurrenceNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(NcRecurrenceValidationException.class)
    public ProblemDetail refus(NcRecurrenceValidationException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
