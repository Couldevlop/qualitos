package com.openlab.qualitos.quality.procedure.application;

/** Le fil de fond des générations est plein : rien n'est lancé, on réessaie plus tard. */
public class ProcedureGenerationSaturatedException extends RuntimeException {

    public static final String MESSAGE = "Trop de rédactions par l'IA sont en cours : réessayez dans un instant.";

    public ProcedureGenerationSaturatedException() {
        super(MESSAGE);
    }
}
