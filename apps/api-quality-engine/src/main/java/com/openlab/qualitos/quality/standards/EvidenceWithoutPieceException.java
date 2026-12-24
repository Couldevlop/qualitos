package com.openlab.qualitos.quality.standards;

/** Une preuve sans document, sans enregistrement et sans lien : elle ne prouve rien. */
public class EvidenceWithoutPieceException extends RuntimeException {

    public EvidenceWithoutPieceException() {
        super("An evidence needs a document, a record or a link");
    }
}
