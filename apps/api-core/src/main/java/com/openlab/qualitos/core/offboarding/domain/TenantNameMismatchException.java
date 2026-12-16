package com.openlab.qualitos.core.offboarding.domain;

/** Le nom saisi pour confirmer l'effacement n'est pas celui du client. */
public class TenantNameMismatchException extends RuntimeException {
    public TenantNameMismatchException() {
        super("Le nom saisi ne correspond pas au nom du client : l'effacement n'est pas confirmé.");
    }
}
