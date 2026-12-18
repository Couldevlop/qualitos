package com.openlab.qualitos.quality.procedure.application;

import java.util.UUID;

/**
 * Verse une procédure approuvée dans la GED, comme document de type PROCÉDURE rangé
 * sous le processus documentaire choisi.
 */
public interface GedPublicationPort {

    Published publish(PublishRequest request);

    /**
     * @param existingDocumentId le document déjà créé pour une version antérieure, ou
     *                           {@code null} pour un premier versement
     */
    record PublishRequest(UUID existingDocumentId, String code, String titre, String description,
                          UUID ownerAccountId, UUID processId, String textContent, String changeNote,
                          byte[] pdf, String pdfFilename) {
    }

    record Published(UUID documentId, String code) {
    }
}
