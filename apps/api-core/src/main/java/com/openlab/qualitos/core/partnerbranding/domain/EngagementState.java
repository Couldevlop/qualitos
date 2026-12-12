package com.openlab.qualitos.core.partnerbranding.domain;

/** L'état d'un accord, tel que la marque des rapports a besoin de le connaître. */
public enum EngagementState {
    PROPOSED,
    GRANTED,
    DECLINED,
    REVOKED;

    /** Refusé ou repris : l'accord n'ouvrira plus rien, il ne reçoit plus de consentement. */
    public boolean closed() {
        return this == DECLINED || this == REVOKED;
    }
}
