package com.openlab.qualitos.quality.dashboards.export.web;

import com.openlab.qualitos.quality.dashboards.export.application.ReportCoBrandingPort.CoBrandingUnavailableException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

/**
 * La marque du cabinet due au rapport n'a pas pu être lue (ADR 0160) : 503, et
 * la raison. Le rapport n'est pas produit ; il le sera à la tentative suivante.
 */
@RestControllerAdvice(assignableTypes = DashboardExportController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DashboardExportExceptionHandler {

    @ExceptionHandler(CoBrandingUnavailableException.class)
    public ProblemDetail coBrandingUnavailable(CoBrandingUnavailableException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
        problem.setType(URI.create("https://qualitos.io/errors/report-branding-unavailable"));
        problem.setTitle("Report Branding Unavailable");
        return problem;
    }
}
