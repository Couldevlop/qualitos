package com.openlab.qualitos.quality.nonconformity.photoanalysis.domain;

/** La pièce n'est ni une photo JPEG ni une photo PNG. */
public class PhotoNotReadableException extends RuntimeException {

    public PhotoNotReadableException() {
        super("Seule une photo JPEG ou PNG peut être analysée");
    }
}
