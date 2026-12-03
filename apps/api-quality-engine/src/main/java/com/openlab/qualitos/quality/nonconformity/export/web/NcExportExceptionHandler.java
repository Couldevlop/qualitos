package com.openlab.qualitos.quality.nonconformity.export.web;

import com.openlab.qualitos.quality.export.domain.ExportRefusedException;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Les refus d'extraction, rendus lisibles.
 *
 * <p>{@code @Order(HIGHEST_PRECEDENCE)} parce qu'un filet global
 * {@code @ExceptionHandler(Exception.class)} répondrait 500 sinon, et le
 * demandeur ne saurait pas qu'il lui suffisait de cocher une colonne.
 *
 * <p>{@code userMessage} et {@code reasons}, jamais {@code detail} : c'est la
 * convention du dépôt, et le front n'affiche que ces deux-là (OWASP A09).
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = NcExportController.class)
public class NcExportExceptionHandler {

    @ExceptionHandler(ExportRefusedException.class)
    public ProblemDetail onRefus(ExportRefusedException e) {
        ProblemDetail detail = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        detail.setProperty("userMessage", e.getMessage());
        detail.setProperty("reasons", e.reasons());
        return detail;
    }
}
