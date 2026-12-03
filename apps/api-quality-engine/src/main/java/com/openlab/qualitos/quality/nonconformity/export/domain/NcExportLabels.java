package com.openlab.qualitos.quality.nonconformity.export.domain;

import java.util.Locale;
import java.util.Map;

/**
 * Les mots du classeur, tels que l'écran les affiche.
 *
 * <p><b>AUCUN LIBELLÉ N'EST ÉCRIT DANS LE SERVEUR.</b> L'application se lit en
 * six langues (§15.1), et ses traductions vivent dans les catalogues du front,
 * une par locale. Un en-tête « Référence » figé ici rendrait un classeur
 * français à qui travaille en anglais ou en arabe — et il faudrait, pour le
 * traduire, une seconde chaîne de traduction côté serveur, qui n'existe pas :
 * ce module n'a ni {@code messages.properties} ni {@code MessageSource}.
 *
 * <p>Le demandeur envoie donc les mots qu'il a sous les yeux. Le serveur garde
 * ce qui le concerne : la LISTE BLANCHE des colonnes extractibles, qui est une
 * protection, pas un texte.
 *
 * <p>Un libellé manquant se remplace par le code. C'est volontaire : une
 * colonne dont la traduction a été oubliée se voit dans le fichier, au lieu
 * d'arriver sans en-tête.
 *
 * @param headers le libellé de chaque colonne, par le nom de la colonne
 * @param values  le libellé de chaque valeur codée (état, gravité, catégorie,
 *                origine), par son code
 */
public record NcExportLabels(Map<String, String> headers, Map<String, String> values) {

    public NcExportLabels {
        headers = normalise(headers);
        values = normalise(values);
    }

    /** Sans aucun libellé : les codes se rendent tels quels. */
    public static NcExportLabels none() {
        return new NcExportLabels(Map.of(), Map.of());
    }

    /** L'en-tête de cette colonne, ou son nom quand il n'a pas été fourni. */
    public String header(NcExportColumn column) {
        return headers.getOrDefault(column.name(), column.name());
    }

    /** Le libellé de ce code, ou le code lui-même. */
    public String value(String code) {
        if (code == null || code.isBlank()) {
            return code;
        }
        String propre = code.strip();
        return values.getOrDefault(propre.toUpperCase(Locale.ROOT), propre);
    }

    private static Map<String, String> normalise(Map<String, String> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        // Clés en majuscules et valeurs nulles ecartees : la table vient d'une
        // requete, elle n'est pas forcement propre, et une valeur nulle ferait
        // echouer Map.copyOf.
        java.util.Map<String, String> propre = new java.util.LinkedHashMap<>();
        source.forEach((k, v) -> {
            if (k != null && !k.isBlank() && v != null && !v.isBlank()) {
                propre.put(k.strip().toUpperCase(Locale.ROOT), v.strip());
            }
        });
        return Map.copyOf(propre);
    }
}
