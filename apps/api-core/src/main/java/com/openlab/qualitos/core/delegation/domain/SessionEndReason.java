package com.openlab.qualitos.core.delegation.domain;

/** Pourquoi une session a pris fin avant son échéance. */
public enum SessionEndReason {

    /** Le délégué a quitté la session. */
    CLOSED_BY_DELEGATE,

    /** L'administrateur du client l'a reprise. */
    REVOKED_BY_CUSTOMER
}
