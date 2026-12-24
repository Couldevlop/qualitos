package com.openlab.qualitos.quality.nonconformity.photoanalysis.domain;

import java.util.List;

/** Ce que l'IA dit d'une photo : ce qu'elle montre, et les défauts visibles, qui peuvent être aucun. */
public record PhotoReading(String subject, List<PhotoDefect> defects) {

    public static final int MAX_DEFECTS = 5;

    public PhotoReading {
        if (subject == null || subject.isBlank() || defects == null || defects.size() > MAX_DEFECTS) {
            throw new IllegalArgumentException("Une lecture dit ce que montre la photo, et cinq défauts au plus");
        }
        defects = List.copyOf(defects);
    }
}
