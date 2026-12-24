package com.openlab.qualitos.quality.procedure.domain;

import java.util.stream.Stream;

/**
 * La langue dans laquelle la procédure est rédigée, exportée et relue par l'IA : les
 * quatre langues de la génération documentaire du Standards Hub, le français par défaut.
 */
public enum ProcedureLanguage {
    FR("fr", "français"),
    EN("en", "anglais"),
    ES("es", "espagnol"),
    DE("de", "allemand");

    private final String code;
    private final String label;

    ProcedureLanguage(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String code() {
        return code;
    }

    /** Le nom de la langue, en français, tel que l'invite et les messages l'emploient. */
    public String label() {
        return label;
    }

    /**
     * Une langue absente vaut le français : c'est la langue de toutes les procédures
     * enregistrées avant que le choix n'existe.
     *
     * @throws ProcedureValidationException si le code n'est pas dans la liste
     */
    public static ProcedureLanguage fromCode(String code) {
        if (code == null || code.isBlank()) {
            return FR;
        }
        return Stream.of(values()).filter(l -> l.code.equals(code)).findFirst()
                .orElseThrow(() -> new ProcedureValidationException("Langue de rédaction inconnue."));
    }
}
