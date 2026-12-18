package com.openlab.qualitos.quality.procedure.domain;

/** Un geste que l'état de la procédure n'autorise pas (valider un document approuvé…). */
public class ProcedureStateException extends RuntimeException {
    public ProcedureStateException(String message) {
        super(message);
    }
}
