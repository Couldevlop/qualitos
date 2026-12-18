package com.openlab.qualitos.quality.procedure.domain;

/** Une donnée refusée : hors des listes fermées, trop longue, incomplète. */
public class ProcedureValidationException extends RuntimeException {
    public ProcedureValidationException(String message) {
        super(message);
    }
}
