package com.openlab.qualitos.footprint;

/** Le schéma ne permet pas d'établir ou d'appliquer l'empreinte d'un client. */
public class FootprintException extends RuntimeException {

    public FootprintException(String message) {
        super(message);
    }

    public FootprintException(String message, Throwable cause) {
        super(message, cause);
    }
}
