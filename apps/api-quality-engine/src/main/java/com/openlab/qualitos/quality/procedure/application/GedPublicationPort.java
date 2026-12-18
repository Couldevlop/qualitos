package com.openlab.qualitos.quality.procedure.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Verse une procédure approuvée dans la GED, comme document de type PROCÉDURE rangé
 * sous le processus documentaire choisi, avec la preuve de son approbation scellée :
 * la GED la vérifie, puis approuve et publie la version (ADR 0168).
 */
public interface GedPublicationPort {

    Published publish(PublishRequest request);

    /**
     * @param existingDocumentId le document déjà créé pour une version antérieure, ou
     *                           {@code null} pour un premier versement
     */
    record PublishRequest(UUID existingDocumentId, String code, String titre, String description,
                          UUID ownerAccountId, UUID processId, String textContent, String changeNote,
                          byte[] pdf, String pdfFilename, SealProof seal) {
    }

    /**
     * La preuve de l'approbation : le contenu approuvé sous sa forme canonique, son
     * empreinte, la signature hybride, la référence d'ancrage et les signataires.
     */
    record SealProof(UUID procedureId, String version, String sealedHash, String canonicalContent,
                     String signature, String anchorTxRef, List<SignedBy> signatories) {
    }

    record SignedBy(UUID accountId, String displayName, String function, Instant signedAt, String signedHash) {
    }

    record Published(UUID documentId, String code) {
    }
}
