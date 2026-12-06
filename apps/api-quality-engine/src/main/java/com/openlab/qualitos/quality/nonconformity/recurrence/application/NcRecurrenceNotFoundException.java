package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import java.util.UUID;

/** L'écart demandé n'existe pas chez ce client. */
public class NcRecurrenceNotFoundException extends RuntimeException {

    public NcRecurrenceNotFoundException(UUID ncId) {
        super("Ecart introuvable : " + ncId);
    }
}
