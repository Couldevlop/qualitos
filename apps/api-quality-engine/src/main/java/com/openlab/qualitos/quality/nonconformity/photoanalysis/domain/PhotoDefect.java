package com.openlab.qualitos.quality.nonconformity.photoanalysis.domain;

/**
 * Un défaut que l'IA dit voir sur la photo.
 *
 * @param confidence la confiance que le modèle déclare (0 à 100) ; ce n'est pas une mesure
 */
public record PhotoDefect(String name, String location, String description, int confidence) {

    public PhotoDefect {
        if (name == null || name.isBlank() || description == null || description.isBlank()) {
            throw new IllegalArgumentException("Un défaut a un nom et dit ce qui se voit");
        }
        if (confidence < 0 || confidence > 100) {
            throw new IllegalArgumentException("La confiance va de 0 à 100");
        }
    }
}
