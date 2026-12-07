package com.openlab.qualitos.quality.capa.recurrencemeasure.application;

/** Réponse refusée : les récidives relevées ne la permettent pas. */
public class RecurrenceMeasureValidationException extends RuntimeException {
    public RecurrenceMeasureValidationException(String message) { super(message); }
}
