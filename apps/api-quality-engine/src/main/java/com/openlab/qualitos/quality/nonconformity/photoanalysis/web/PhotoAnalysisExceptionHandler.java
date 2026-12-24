package com.openlab.qualitos.quality.nonconformity.photoanalysis.web;

import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoNotFoundException;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.domain.PhotoNotReadableException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

/** Les refus du module en RFC 7807, limités à son contrôleur. */
@RestControllerAdvice(assignableTypes = PhotoAnalysisController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PhotoAnalysisExceptionHandler {

    @ExceptionHandler(PhotoNotFoundException.class)
    public ProblemDetail notFound(PhotoNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ex.getMessage(), "nc-photo-not-found", "NC Photo Not Found");
    }

    @ExceptionHandler(PhotoNotReadableException.class)
    public ProblemDetail notReadable(PhotoNotReadableException ex) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage(), "nc-photo-not-readable",
                "NC Photo Not Readable");
    }

    private static ProblemDetail problem(HttpStatus status, String detail, String type, String title) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detail);
        p.setType(URI.create("https://qualitos.io/errors/" + type));
        p.setTitle(title);
        return p;
    }
}
