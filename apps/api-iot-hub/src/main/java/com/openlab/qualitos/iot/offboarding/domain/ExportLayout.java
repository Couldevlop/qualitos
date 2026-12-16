package com.openlab.qualitos.iot.offboarding.domain;

import java.util.regex.Pattern;

/**
 * La place des données du hub IoT dans l'archive de fin de contrat : un fichier
 * JSON par table sous {@code db/iot-hub/}, à côté des parts des autres services.
 */
public final class ExportLayout {

    /** Le dossier du hub IoT dans l'archive. */
    public static final String FOLDER = "db/iot-hub/";

    private static final Pattern TABLE = Pattern.compile("[a-z_][a-z0-9_]{0,62}");

    private ExportLayout() {
    }

    /** Le nom d'entrée d'une table ; un nom qui sortirait du dossier est refusé. */
    public static String entryFor(String table) {
        if (table == null || !TABLE.matcher(table).matches()) {
            throw new IllegalArgumentException("nom de table refusé dans l'archive : " + table);
        }
        return FOLDER + table + ".json";
    }
}
