package com.openlab.qualitos.quality.procedure.domain;

/** Le demandeur a déjà une génération en cours : une à la fois. */
public class GenerationAlreadyRunningException extends RuntimeException {
    public GenerationAlreadyRunningException() {
        super("Une rédaction par l'IA est déjà en cours : attendez qu'elle aboutisse.");
    }
}
