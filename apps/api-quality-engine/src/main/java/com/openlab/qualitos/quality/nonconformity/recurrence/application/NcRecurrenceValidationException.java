package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import com.openlab.qualitos.quality.nonconformity.NcValidationException;

/**
 * La récidive déclarée ne tient pas : écart inconnu, ou lien impossible.
 *
 * <p>Elle HÉRITE du refus de saisie du module NC, et le conseil local ne fait
 * plus que redire son statut. Deux conseils de priorité {@code HIGHEST_PRECEDENCE}
 * — celui du socle NC et celui d'un module — se consultent dans un ordre que
 * rien ne fixe : le refus sortait tantôt en 400, tantôt en 500. L'héritage
 * supprime la course au lieu de parier sur elle.
 */
public class NcRecurrenceValidationException extends NcValidationException {

    public NcRecurrenceValidationException(String message) {
        super(message);
    }
}
