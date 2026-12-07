package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import com.openlab.qualitos.quality.nonconformity.NcNotFoundException;

import java.util.UUID;

/**
 * L'écart demandé n'existe pas chez ce client — ou le lecteur n'a pas le droit
 * de le voir, et les deux ne se distinguent pas (ADR 0081).
 *
 * <p>Elle HÉRITE de {@link NcNotFoundException}, que le conseil du socle NC
 * traduit en 404. Deux conseils de priorité {@code HIGHEST_PRECEDENCE} se
 * consultent dans un ordre que rien ne fixe, et la relecture d'un écart hors
 * portée rendait un 500 : l'héritage supprime la course au lieu de parier sur
 * elle.
 */
public class NcRecurrenceNotFoundException extends NcNotFoundException {

    public NcRecurrenceNotFoundException(UUID ncId) {
        super(ncId);
    }
}
