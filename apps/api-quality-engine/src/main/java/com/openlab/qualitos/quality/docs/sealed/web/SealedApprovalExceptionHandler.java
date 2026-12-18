package com.openlab.qualitos.quality.docs.sealed.web;

import com.openlab.qualitos.quality.common.ProblemDetails;
import com.openlab.qualitos.quality.docs.sealed.application.SealedDocumentNotFoundException;
import com.openlab.qualitos.quality.docs.sealed.domain.SealedApprovalRefusedException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Les refus de l'approbation scellée. Global : le refus survient aussi pendant le
 * versement d'une procédure (« Valider et créer le processus »), qui répond alors
 * 409 sans rien avoir publié.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class SealedApprovalExceptionHandler {

    @ExceptionHandler(SealedApprovalRefusedException.class)
    public ProblemDetail refused(SealedApprovalRefusedException ex) {
        return ProblemDetails.of(HttpStatus.CONFLICT, ex.getMessage(), "sealed-approval-refused",
                "Sealed Approval Refused");
    }

    @ExceptionHandler(SealedDocumentNotFoundException.class)
    public ProblemDetail notFound(SealedDocumentNotFoundException ex) {
        return ProblemDetails.of(HttpStatus.NOT_FOUND, ex.getMessage(), "document-not-found",
                "Document Not Found");
    }
}
