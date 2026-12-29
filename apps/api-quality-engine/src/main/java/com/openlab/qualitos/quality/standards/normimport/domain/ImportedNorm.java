package com.openlab.qualitos.quality.standards.normimport.domain;

import com.openlab.qualitos.quality.standards.ObligationLevel;
import com.openlab.qualitos.quality.standards.RiskLevel;

import java.util.List;
import java.util.stream.Stream;

/** La norme lue dans le classeur. Un champ absent est vide, jamais {@code null}, sauf le risque. */
public record ImportedNorm(String code, String name, String version, String publisher, List<Section> sections) {

    public record Section(String code, String title, List<Clause> clauses) {
    }

    public record Clause(String code, String title, List<Requirement> requirements) {
    }

    /** @param risk {@code null} si la colonne est vide */
    public record Requirement(String code, String text, ObligationLevel obligation, String evidence, RiskLevel risk) {
    }

    public Stream<Clause> clauses() {
        return sections.stream().flatMap(s -> s.clauses().stream());
    }

    public Stream<Requirement> requirements() {
        return clauses().flatMap(c -> c.requirements().stream());
    }
}
