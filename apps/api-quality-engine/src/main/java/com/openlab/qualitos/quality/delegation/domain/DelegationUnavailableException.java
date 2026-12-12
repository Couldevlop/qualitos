package com.openlab.qualitos.quality.delegation.domain;

/**
 * {@code api-core} n'a pas pu revérifier la session : le moteur ne laisse rien
 * passer (ADR 0158 §4). Une délégation qu'on ne peut pas vérifier n'est pas une
 * délégation valide.
 */
public class DelegationUnavailableException extends RuntimeException {

    public DelegationUnavailableException(String detail) {
        super(detail);
    }

    public DelegationUnavailableException(String detail, Throwable cause) {
        super(detail, cause);
    }
}
