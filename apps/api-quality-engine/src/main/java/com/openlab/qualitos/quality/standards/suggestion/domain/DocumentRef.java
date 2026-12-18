package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.util.UUID;

/**
 * La version du document que l'IA a lue, figée sur la suggestion : la décision
 * porte sur CETTE version, et le journal le dira.
 */
public record DocumentRef(UUID documentId, String title, UUID versionId, int versionNumber,
                          String versionStatus, boolean signed, String contentHash) {

    public DocumentRef {
        if (documentId == null || versionId == null || title == null || title.isBlank()) {
            throw new IllegalArgumentException("Une preuve se désigne par son document et sa version");
        }
    }
}
