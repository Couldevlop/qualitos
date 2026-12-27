package com.openlab.qualitos.quality.pdca.domain;

/**
 * Saisie d'étape refusée : champ d'une autre phase, changement de phase, texte
 * trop long ou mesure hors format. Mappée en 400 Bad Request.
 */
public class PdcaStepContentException extends RuntimeException {
    public PdcaStepContentException(String message) {
        super(message);
    }
}
