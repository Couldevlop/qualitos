package com.openlab.qualitos.core.contributor.domain;

import java.util.UUID;

/** Le décompte des membres d'un client, tel que l'annuaire le tient (ADR 0162). */
public interface MemberCensus {

    /** Les membres actifs qui portent au moins un rôle de {@link MemberSeat#WRITING_ROLES}. */
    long activeContributors(UUID tenantId);

    /** Tous les membres actifs, contributeurs et lecteurs. */
    long activeMembers(UUID tenantId);
}
