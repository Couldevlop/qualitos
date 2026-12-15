package com.openlab.qualitos.core.offboarding.domain;

/** L'opération ne correspond pas à l'état de la fin de contrat. */
public class OffboardingStateException extends RuntimeException {
    public OffboardingStateException(String message) {
        super(message);
    }
}
