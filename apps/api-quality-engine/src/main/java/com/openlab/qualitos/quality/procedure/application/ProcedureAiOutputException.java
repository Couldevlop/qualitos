package com.openlab.qualitos.quality.procedure.application;

/** La réponse de l'IA n'a pas la forme demandée : elle n'entre pas dans le document. */
public class ProcedureAiOutputException extends RuntimeException {
    public ProcedureAiOutputException(String message) {
        super(message);
    }

    public ProcedureAiOutputException(String message, Throwable cause) {
        super(message, cause);
    }
}
