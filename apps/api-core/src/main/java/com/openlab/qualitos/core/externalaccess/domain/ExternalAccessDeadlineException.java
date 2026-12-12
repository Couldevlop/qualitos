package com.openlab.qualitos.core.externalaccess.domain;

/** Une échéance d'auditeur externe manquante ou passée, à la saisie. */
public class ExternalAccessDeadlineException extends RuntimeException {

    public ExternalAccessDeadlineException(String message) {
        super(message);
    }
}
