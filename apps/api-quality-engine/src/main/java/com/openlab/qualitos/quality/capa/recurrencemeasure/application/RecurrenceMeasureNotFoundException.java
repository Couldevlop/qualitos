package com.openlab.qualitos.quality.capa.recurrencemeasure.application;

/** Dossier absent du périmètre de la mesure par récidive. */
public class RecurrenceMeasureNotFoundException extends RuntimeException {
    public RecurrenceMeasureNotFoundException(String message) { super(message); }
}
