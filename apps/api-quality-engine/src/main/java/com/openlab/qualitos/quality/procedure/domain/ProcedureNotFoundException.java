package com.openlab.qualitos.quality.procedure.domain;

import java.util.UUID;

/** Procédure inconnue, ou d'un autre client : les deux répondent de même. */
public class ProcedureNotFoundException extends RuntimeException {
    public ProcedureNotFoundException(UUID id) {
        super("Procédure introuvable : " + id);
    }
}
