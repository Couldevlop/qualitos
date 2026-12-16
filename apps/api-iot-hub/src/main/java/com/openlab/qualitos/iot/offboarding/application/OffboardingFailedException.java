package com.openlab.qualitos.iot.offboarding.application;

/** L'export ou l'effacement des données d'un client n'a pas pu aller au bout. */
public class OffboardingFailedException extends RuntimeException {

    public OffboardingFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
