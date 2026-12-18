package com.openlab.qualitos.quality.procedure.domain;

import java.util.Arrays;

/** Les natures de section du document, avec leur nom d'échange (celui de la maquette). */
public enum SectionType {
    TEXT("text"), LIST("list"), TABLE("table"), STEPS("steps"), TURTLE("turtle"),
    ORG("org"), HIST("hist"), SIG("sig");

    private final String json;

    SectionType(String json) {
        this.json = json;
    }

    public String json() {
        return json;
    }

    public static SectionType fromJson(String value) {
        return Arrays.stream(values()).filter(t -> t.json.equals(value)).findFirst()
                .orElseThrow(() -> new ProcedureValidationException("Type de section inconnu : " + value));
    }

    /** L'historique et l'approbation se calculent : ils ne se suppriment pas. */
    public boolean structural() {
        return this == HIST || this == SIG;
    }

    /** Ce que l'IA peut réécrire : tout sauf les sections calculées et l'organigramme. */
    public boolean aiEditable() {
        return this != HIST && this != SIG && this != ORG;
    }
}
