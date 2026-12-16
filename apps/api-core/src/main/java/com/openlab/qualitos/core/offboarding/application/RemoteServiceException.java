package com.openlab.qualitos.core.offboarding.application;

/** Un service appelé (moteur, hub IoT, fournisseur d'identité) a refusé ou n'a pas répondu. */
public class RemoteServiceException extends RuntimeException {
    public RemoteServiceException(String message, Throwable cause) {
        super(message, cause);
    }

    public RemoteServiceException(String message) {
        super(message);
    }
}
