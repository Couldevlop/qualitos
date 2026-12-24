package com.openlab.qualitos.quality.nonconformity.photoanalysis.domain;

import java.util.UUID;

/** L'écart ou la photo n'existe pas pour ce lecteur. */
public class PhotoNotFoundException extends RuntimeException {

    public PhotoNotFoundException(UUID id) {
        super("Photo ou non-conformité introuvable : " + id);
    }
}
