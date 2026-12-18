package com.openlab.qualitos.quality.procedure.domain;

/** Seul le compte désigné appose sa signature : personne ne signe pour un autre. */
public class ProcedureSignatureForbiddenException extends RuntimeException {
    public ProcedureSignatureForbiddenException(String message) {
        super(message);
    }
}
