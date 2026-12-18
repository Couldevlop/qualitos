package com.openlab.qualitos.quality.procedure.domain;

/**
 * La signature portait sur une empreinte qui n'est plus celle du document : il a
 * changé entre la lecture et la signature. Signer quand même engagerait sur un texte
 * que le signataire n'a pas lu.
 */
public class ProcedureStaleContentException extends RuntimeException {
    public ProcedureStaleContentException(String message) {
        super(message);
    }
}
