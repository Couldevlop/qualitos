package com.openlab.qualitos.quality.nonconformity.photoanalysis.domain;

import java.util.Set;
import java.util.UUID;

/** Une pièce jointe à l'écart : une photo que l'IA sait lire, ou autre chose. */
public record PhotoRef(UUID id, String contentType) {

    /** Les formats que le modèle local lit ; un document, une photo HEIC ou WebP n'en sont pas. */
    private static final Set<String> READABLE = Set.of("image/jpeg", "image/png");

    public PhotoRef {
        if (id == null) {
            throw new IllegalArgumentException("Une pièce jointe a un identifiant");
        }
    }

    public boolean isReadable() {
        return contentType != null && READABLE.contains(contentType);
    }
}
