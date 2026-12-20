package com.openlab.qualitos.quality.storyboard.web;

import com.openlab.qualitos.quality.common.ProblemDetails;
import com.openlab.qualitos.quality.storyboard.domain.InvalidKpiSelectionException;
import com.openlab.qualitos.quality.storyboard.domain.InvalidStoryboardMonthException;
import com.openlab.qualitos.quality.storyboard.domain.StoryboardKpiInactiveException;
import com.openlab.qualitos.quality.storyboard.domain.StoryboardKpiNotFoundException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Les refus du préremplissage, dits par le module lui-même (même motif que les autres modules). */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class StoryboardPrefillExceptionHandler {

    @ExceptionHandler(InvalidStoryboardMonthException.class)
    public ProblemDetail handleInvalidMonth(InvalidStoryboardMonthException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST, ex.getMessage(),
                "storyboard-invalid-period", "Invalid Storyboard Period");
    }

    @ExceptionHandler(InvalidKpiSelectionException.class)
    public ProblemDetail handleInvalidSelection(InvalidKpiSelectionException ex) {
        return ProblemDetails.of(HttpStatus.BAD_REQUEST, ex.getMessage(),
                "storyboard-invalid-kpi-selection", "Invalid KPI Selection");
    }

    @ExceptionHandler(StoryboardKpiNotFoundException.class)
    public ProblemDetail handleNotFound(StoryboardKpiNotFoundException ex) {
        return ProblemDetails.of(HttpStatus.NOT_FOUND, ex.getMessage(),
                "storyboard-kpi-not-found", "KPI Not Found");
    }

    @ExceptionHandler(StoryboardKpiInactiveException.class)
    public ProblemDetail handleInactive(StoryboardKpiInactiveException ex) {
        return ProblemDetails.of(HttpStatus.CONFLICT, ex.getMessage(),
                "storyboard-kpi-inactive", "KPI Not Active");
    }
}
