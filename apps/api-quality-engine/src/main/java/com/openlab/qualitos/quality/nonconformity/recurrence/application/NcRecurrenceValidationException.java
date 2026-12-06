package com.openlab.qualitos.quality.nonconformity.recurrence.application;

/** La récidive déclarée ne tient pas : écart inconnu, ou lien impossible. */
public class NcRecurrenceValidationException extends RuntimeException {

    public NcRecurrenceValidationException(String message) {
        super(message);
    }
}
