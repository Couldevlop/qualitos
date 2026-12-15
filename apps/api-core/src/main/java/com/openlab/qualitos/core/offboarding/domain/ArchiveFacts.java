package com.openlab.qualitos.core.offboarding.domain;

import java.util.Objects;

/** L'archive d'export telle que le moteur l'a déposée. */
public record ArchiveFacts(String sha256, long sizeBytes, int fileCount, String manifestSha256) {
    public ArchiveFacts {
        Objects.requireNonNull(sha256, "sha256");
        Objects.requireNonNull(manifestSha256, "manifestSha256");
    }
}
