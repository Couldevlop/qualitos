package com.openlab.qualitos.core.offboarding.application;

/** Aucun client, ou aucune fin de contrat pour ce client. */
public class OffboardingNotFoundException extends RuntimeException {
    public OffboardingNotFoundException(String message) {
        super(message);
    }
}
