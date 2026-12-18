package com.openlab.qualitos.quality.docs.sealed.domain;

/**
 * Les modules dont la GED reconnaît l'approbation scellée. Le préfixe est celui
 * que le module place en tête du message qu'il signe : une signature posée pour un
 * autre usage ne se fait pas passer pour une approbation.
 */
public enum SealSource {

    /** « Nouveau processus » (ADR 0166) : une procédure approuvée par ses signataires. */
    PROCEDURE("procedure");

    private final String prefix;

    SealSource(String prefix) {
        this.prefix = prefix;
    }

    public String prefix() {
        return prefix;
    }
}
