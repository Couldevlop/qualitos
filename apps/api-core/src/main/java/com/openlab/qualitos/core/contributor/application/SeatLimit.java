package com.openlab.qualitos.core.contributor.application;

/**
 * Le plafond de contributeurs de la licence, tel que l'édition le décide
 * (ADR 0082, ADR 0162). Sans plafond, rien n'est refusé.
 */
@FunctionalInterface
public interface SeatLimit {

    /**
     * @param contributorsBefore les contributeurs AVANT l'arrivée du nouveau,
     *                           membres et consultants confondus
     * @throws RuntimeException le refus de l'édition si la place manque
     */
    void ensureRoomForOneMore(long contributorsBefore);
}
