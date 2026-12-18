package com.openlab.qualitos.quality.procedure.application;

/** L'annuaire ne répond pas : on ne désigne personne à l'aveugle. */
public class ProcedureDirectoryUnavailableException extends RuntimeException {
    public ProcedureDirectoryUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
