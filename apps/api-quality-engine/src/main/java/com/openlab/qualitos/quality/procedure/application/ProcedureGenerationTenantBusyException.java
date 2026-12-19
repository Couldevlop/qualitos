package com.openlab.qualitos.quality.procedure.application;

/** Le client occupe déjà toutes ses places au fil de fond : rien n'est lancé, on réessaie plus tard. */
public class ProcedureGenerationTenantBusyException extends RuntimeException {

    public static final String MESSAGE =
            "Votre organisation a déjà plusieurs rédactions par l'IA en cours : réessayez quand l'une aura abouti.";

    public ProcedureGenerationTenantBusyException() {
        super(MESSAGE);
    }
}
