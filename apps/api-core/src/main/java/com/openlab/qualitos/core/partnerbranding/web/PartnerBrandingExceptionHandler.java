package com.openlab.qualitos.core.partnerbranding.web;

import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.ReportBrandingRefusedException;
import com.openlab.qualitos.core.partnerbranding.application.PartnerBrandingPorts.ReportBrandingUnavailableException;
import com.openlab.qualitos.core.partnerbranding.domain.CoBrandingConflictException;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrandingNotFoundException;
import com.openlab.qualitos.core.partnerbranding.domain.PartnerBrandingRejectedException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.Instant;

/** Les refus de la marque des cabinets, chacun avec son statut et sa raison. */
@RestControllerAdvice(assignableTypes = {
        PartnerFirmBrandingController.class,
        ReportCoBrandingConsentController.class,
        DelegatedReportBrandingController.class})
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PartnerBrandingExceptionHandler {

    @ExceptionHandler(PartnerBrandingRejectedException.class)
    public ProblemDetail rejected(PartnerBrandingRejectedException ex) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "partner-branding-rejected",
                "Partner Branding Rejected", ex.getMessage());
        problem.setProperty("reason", ex.reason().name());
        return problem;
    }

    @ExceptionHandler(PartnerBrandingNotFoundException.class)
    public ProblemDetail notFound(PartnerBrandingNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "partner-branding-not-found", "Not Found", ex.getMessage());
    }

    @ExceptionHandler(CoBrandingConflictException.class)
    public ProblemDetail conflict(CoBrandingConflictException ex) {
        return problem(HttpStatus.CONFLICT, "report-branding-conflict", "Report Branding Conflict",
                ex.getMessage());
    }

    @ExceptionHandler(ReportBrandingRefusedException.class)
    public ProblemDetail refused(ReportBrandingRefusedException ex) {
        return problem(HttpStatus.FORBIDDEN, "delegation-refused", "Delegation Refused", ex.getMessage());
    }

    @ExceptionHandler(ReportBrandingUnavailableException.class)
    public ProblemDetail unavailable(ReportBrandingUnavailableException ex) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "delegation-unavailable", "Delegation Unavailable",
                ex.getMessage());
    }

    private static ProblemDetail problem(HttpStatus status, String type, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("https://qualitos.io/errors/" + type));
        problem.setTitle(title);
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
