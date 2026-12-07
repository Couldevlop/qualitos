package com.openlab.qualitos.quality.export.web;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/**
 * CE QUE DEMANDE UNE EXTRACTION : des colonnes, et les mots pour les dire.
 *
 * <p>En POST bien qu'il s'agisse d'une lecture : la demande porte les libellés
 * de toutes les colonnes dans la langue de qui regarde, ce qui ne tient pas
 * dans une URL — et des libellés arabes ou japonais y seraient encodés
 * caractère par caractère.
 *
 * <p>LES BORNES SONT UN CONTRÔLE, pas une politesse : sans elles, une seule
 * requête pourrait porter des mégaoctets de libellés, tous retenus en mémoire
 * le temps d'écrire le classeur. {@code @NotEmpty} sur les colonnes refuse la
 * demande vide dès la validation, avant d'atteindre le domaine.
 *
 * <p>Partagé entre les extractions, parce que ces bornes ne doivent pas
 * exister en deux exemplaires : l'une se corrige, l'autre reste.
 */
public record ExportRequest(
        /** Les colonnes cochées, par leur nom. La liste blanche est côté domaine. */
        @NotEmpty List<@Size(max = 40) String> columns,
        /** L'en-tête de chaque colonne, par son nom. */
        @Size(max = 40) Map<@Size(max = 40) String, @Size(max = 120) String> headers,
        /** Le libellé des valeurs codées — statut, gravité, oui/non. */
        @Size(max = 200) Map<@Size(max = 60) String, @Size(max = 120) String> values,
        /** Le nom de l'onglet, tel qu'il se lira dans le tableur. */
        @Size(max = 80) String sheetName,
        /** Le nom proposé au téléchargement. */
        @Size(max = 120) String fileName) {
}
