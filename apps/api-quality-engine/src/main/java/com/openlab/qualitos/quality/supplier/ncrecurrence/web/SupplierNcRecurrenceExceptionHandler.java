package com.openlab.qualitos.quality.supplier.ncrecurrence.web;

import com.openlab.qualitos.quality.common.ProblemDetails;
import com.openlab.qualitos.quality.supplier.ncrecurrence.application.SupplierNcRecurrenceValidationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Les refus du module, traduits sur SES points d'entrée. */
@RestControllerAdvice(assignableTypes = SupplierNcRecurrenceController.class)
public class SupplierNcRecurrenceExceptionHandler {

    @ExceptionHandler(SupplierNcRecurrenceValidationException.class)
    public ProblemDetail handleValidation(SupplierNcRecurrenceValidationException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST, ex.getMessage(),
                "supplier-nc-recurrence-invalid", "Invalid Supplier Non-Conformity Recurrence");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST, ex.getMessage(),
                "supplier-nc-recurrence-invalid", "Invalid Supplier Non-Conformity Recurrence");
    }
}
