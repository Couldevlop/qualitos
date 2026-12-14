package com.openlab.qualitos.core.contributor.application;

/**
 * Ce que la licence voit d'un client (ADR 0162).
 *
 * @param members     les membres du client qui contribuent
 * @param consultants les consultants de cabinets partenaires qui peuvent écrire chez lui
 * @param readers     les membres actifs en lecture seule, qui ne comptent pas
 */
public record ContributorUsage(long members, long consultants, long readers) {

    /** Les places occupées : membres et consultants. */
    public long contributors() {
        return members + consultants;
    }
}
