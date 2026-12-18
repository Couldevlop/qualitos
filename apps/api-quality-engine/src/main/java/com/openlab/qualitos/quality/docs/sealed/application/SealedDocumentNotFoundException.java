package com.openlab.qualitos.quality.docs.sealed.application;

import java.util.UUID;

/** Document ou version absent, ou hors du client : 404 (ADR 0081). */
public class SealedDocumentNotFoundException extends RuntimeException {

    public SealedDocumentNotFoundException(UUID id) {
        super("Document not found: " + id);
    }
}
