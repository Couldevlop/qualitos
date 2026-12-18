package com.openlab.qualitos.quality.procedure.domain;

/** Une étape agit, ou décide (losange du logigramme, avec un retour « non »). */
public enum StepKind {
    ACTION("action"), DECISION("decision");

    private final String json;

    StepKind(String json) {
        this.json = json;
    }

    public String json() {
        return json;
    }

    /** Comme la maquette : tout ce qui n'est pas « decision » est une action. */
    public static StepKind fromJson(String value) {
        return "decision".equals(value) ? DECISION : ACTION;
    }
}
