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

    /**
     * Le refus d'un verdict PASSE PAR {@code userMessage}.
     *
     * <p>C'est le canal déclaré des phrases écrites pour l'utilisateur : sans
     * lui, l'écran retombe sur « Champs invalides — vérifiez le formulaire »,
     * un conseil faux puisque le formulaire est juste, et la seule information
     * utile — de quel côté de la clôture la récidive est née — est perdue.
     * Le message est rédigé ici, pour un lecteur, et ne porte ni nom de classe
     * ni trace.
     */
    @ExceptionHandler(RecurrenceMeasureValidationException.class)
    public ProblemDetail handleValidation(RecurrenceMeasureValidationException ex) {
        ProblemDetail probleme = ProblemDetails.of(HttpStatus.BAD_REQUEST, ex.getMessage(),
                "recurrence-measure-invalid", "Invalid Recurrence Measure Answer");
        probleme.setProperty("userMessage", ex.getMessage());
        return probleme;
    }

    @ExceptionHandler(RecurrenceMeasureNotFoundException.class)
    public ProblemDetail handleNotFound(RecurrenceMeasureNotFoundException ex) {
        return ProblemDetails.of(HttpStatus.NOT_FOUND, ex.getMessage(),
                "recurrence-measure-not-found", "CAPA Not In Recurrence Measure");
    }
}
