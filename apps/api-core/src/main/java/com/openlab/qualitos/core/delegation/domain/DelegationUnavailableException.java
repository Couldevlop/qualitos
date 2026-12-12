package com.openlab.qualitos.core.delegation.domain;

/**
 * La délégation ne peut pas fonctionner sur cette installation : sa clé de
 * signature manque. On refuse, on ne retombe pas sur une clé par défaut.
 */
public class DelegationUnavailableException extends RuntimeException {

    public DelegationUnavailableException(String detail) {
        super(detail);
    }
}
