package com.openlab.qualitos.quality.standards.normimport.application;

/** Le fichier reçu n'est pas un classeur Excel que l'on peut lire. */
public class UnreadableWorkbookException extends RuntimeException {

    public UnreadableWorkbookException(String message) {
        super(message);
    }

    public UnreadableWorkbookException(String message, Throwable cause) {
        super(message, cause);
    }
}
