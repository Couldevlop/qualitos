package com.openlab.qualitos.quality.nonconformity.export.web;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/**
 * Ce qu'une extraction demande.
 *
 * <p>EN CORPS DE REQUÊTE, et non en paramètres d'URL : la demande porte les
 * libellés de dix-sept colonnes et d'une vingtaine de valeurs codées, dans la
 * langue du demandeur. En URL, cela dépasserait les limites usuelles, et des
 * libellés arabes ou japonais y seraient encodés caractère par caractère.
 */
public final class NcExportDto {

    private NcExportDto() {}

    /**
     * @param columns    les colonnes cochées, par leur nom ; le serveur refuse
     *                   tout nom inconnu
     * @param headers    l'en-tête de chaque colonne, dans la langue du
     *                   demandeur ; absent, le nom de la colonne est écrit
     * @param values     le libellé des valeurs codées (état, gravité,
     *                   catégorie, origine), par leur code
     * @param sheetName  le nom de l'onglet ; absent, un nom neutre est posé
     * @param fileName   le nom du fichier proposé au téléchargement
     */
    public record Request(
            @NotEmpty List<@Size(max = 40) String> columns,
            @Size(max = 40) Map<@Size(max = 40) String, @Size(max = 120) String> headers,
            @Size(max = 200) Map<@Size(max = 60) String, @Size(max = 120) String> values,
            @Size(max = 80) String sheetName,
            @Size(max = 120) String fileName) {
    }
}
