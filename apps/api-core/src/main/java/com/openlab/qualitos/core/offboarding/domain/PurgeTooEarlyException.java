package com.openlab.qualitos.core.offboarding.domain;

import java.time.Instant;

/** L'effacement est demandé avant la fin du délai qui suit l'export. */
public class PurgeTooEarlyException extends RuntimeException {

    private final Instant notBefore;

    public PurgeTooEarlyException(Instant notBefore) {
        super("L'effacement n'est possible qu'à partir du " + notBefore
                + " : trente jours après la remise de l'export.");
        this.notBefore = notBefore;
    }

    public Instant notBefore() {
        return notBefore;
    }
}
