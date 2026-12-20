package com.openlab.qualitos.quality.standards.evidenceupload.web;

import com.openlab.qualitos.quality.common.ProblemDetails;
import com.openlab.qualitos.quality.standards.evidenceupload.domain.EvidenceFileRejectedException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Les refus propres au dépôt d'une preuve. Ceux de la GED (type, signature binaire,
 * taille, quota) et du Standards Hub (exigence étrangère, adoption retirée, doublon)
 * sortent par leurs propres gestionnaires, avec leur statut.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = EvidenceUploadController.class)
public class EvidenceUploadExceptionHandler {

    @ExceptionHandler(EvidenceFileRejectedException.class)
    public ProblemDetail rejected(EvidenceFileRejectedException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST, ex.getMessage(),
                "standard-evidence-file-invalid", "Invalid Evidence File");
    }
}
