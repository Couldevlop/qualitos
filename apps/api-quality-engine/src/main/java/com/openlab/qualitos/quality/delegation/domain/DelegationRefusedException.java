package com.openlab.qualitos.quality.delegation.domain;

/** Une requête déléguée ne passe pas : elle porte sa raison, en clair. */
public class DelegationRefusedException extends RuntimeException {

    public DelegationRefusedException(String reason) {
        super(reason);
    }
}
