package com.openlab.qualitos.core.partnerbranding.domain;

/**
 * Une couleur ou un logo de cabinet refusé, avec la raison lisible.
 *
 * <p>La raison est typée pour que l'écran puisse dire laquelle des règles n'est
 * pas tenue sans analyser un message.
 */
public class PartnerBrandingRejectedException extends RuntimeException {

    /** Laquelle des règles de la marque n'est pas tenue. */
    public enum Reason { COLOR, TYPE, SIZE, CONTENT }

    private final Reason reason;

    public PartnerBrandingRejectedException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
