package com.openlab.qualitos.quality.supplier.ncrecurrence.application;

/** Une récidive déclarée que l'on refuse d'enregistrer. */
public class SupplierNcRecurrenceValidationException extends RuntimeException {

    public SupplierNcRecurrenceValidationException(String message) {
        super(message);
    }
}
