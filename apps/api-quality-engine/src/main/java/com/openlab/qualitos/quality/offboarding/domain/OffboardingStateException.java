package com.openlab.qualitos.quality.offboarding.domain;

/** L'opération demandée ne correspond pas à l'état de la fin de contrat. */
public class OffboardingStateException extends RuntimeException {

    public OffboardingStateException(String message) {
        super(message);
    }
}
