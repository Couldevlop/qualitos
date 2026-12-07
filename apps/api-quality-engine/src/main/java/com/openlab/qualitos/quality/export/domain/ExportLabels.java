package com.openlab.qualitos.quality.export.domain;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * LES MOTS DU CLASSEUR, fournis par celui qui le demande.
 *
 * <p>Le serveur ne porte AUCUNE chaîne destinée à être lue : il n'a ni
 * {@code messages.properties} ni {@code MessageSource}, alors que
 * l'application se lit en six langues. Un en-tête figé ici rendrait un
 * classeur français à qui travaille en anglais, en arabe ou en japonais.
 *
 * <p>Deux tables, et non une : les <b>en-têtes</b> sont indexés par le nom de
 * la colonne, les <b>valeurs</b> par le code métier (un état, une gravité, une
 * origine). Un même mot peut être les deux, et les confondre ferait traduire
 * une cellule par un en-tête.
 *
 * <p>Un libellé manquant rend le CODE BRUT, et c'est voulu : l'oubli se voit
 * dans le fichier plutôt que de s'y cacher derrière une cellule vide.
 *
 * <p>Partagé entre les extractions — écarts, écarts fournisseurs — parce que
 * deux copies de cette règle auraient fini par diverger.
 */
public record ExportLabels(Map<String, String> headers, Map<String, String> values) {

    public ExportLabels {
        headers = normalise(headers);
        values = normalise(values);
    }

    /** Sans aucun libellé : les codes se rendent tels quels. */
    public static ExportLabels none() {
        return new ExportLabels(Map.of(), Map.of());
    }

    /** L'en-tête de cette colonne, ou son nom quand il n'a pas été fourni. */
    public String header(String columnName) {
        return headers.getOrDefault(columnName, columnName);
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
        // Clés en majuscules, entrées vides écartées : la table vient d'une
        // requête, elle n'est pas forcément propre, et une valeur nulle ferait
        // échouer Map.copyOf.
        Map<String, String> propre = new LinkedHashMap<>();
        source.forEach((k, v) -> {
            if (k != null && !k.isBlank() && v != null && !v.isBlank()) {
                propre.put(k.strip().toUpperCase(Locale.ROOT), v.strip());
            }
        });
        return Map.copyOf(propre);
    }
}
