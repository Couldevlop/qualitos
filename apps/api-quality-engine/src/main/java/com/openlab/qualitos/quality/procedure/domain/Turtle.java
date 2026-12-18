package com.openlab.qualitos.quality.procedure.domain;

import java.util.List;

/** Le diagramme tortue : entrées, sorties, ressources, méthodes, compétences. */
public record Turtle(List<String> entrees, List<String> sorties, List<String> ressources,
                     List<String> methodes, List<String> competences) {

    public Turtle {
        entrees = ProcedureText.cleanAll(entrees, ProcedureText.CELL, "entrées");
        sorties = ProcedureText.cleanAll(sorties, ProcedureText.CELL, "sorties");
        ressources = ProcedureText.cleanAll(ressources, ProcedureText.CELL, "ressources");
        methodes = ProcedureText.cleanAll(methodes, ProcedureText.CELL, "méthodes");
        competences = ProcedureText.cleanAll(competences, ProcedureText.CELL, "compétences");
    }

    public static Turtle empty() {
        return new Turtle(List.of(), List.of(), List.of(), List.of(), List.of());
    }
}
