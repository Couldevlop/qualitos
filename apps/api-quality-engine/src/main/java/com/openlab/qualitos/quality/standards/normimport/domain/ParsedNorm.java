package com.openlab.qualitos.quality.standards.normimport.domain;

import java.util.List;
import java.util.stream.Stream;

/** Ce que le classeur donne : la norme, telle qu'elle a pu être lue, et ses défauts. */
public record ParsedNorm(ImportedNorm norm, List<ImportIssue> issues) {

    public ParsedNorm {
        issues = List.copyOf(issues);
    }

    public boolean importable() {
        return issues.stream().noneMatch(ImportIssue::blocking);
    }

    public ParsedNorm with(ImportIssue issue) {
        return new ParsedNorm(norm, Stream.concat(Stream.of(issue), issues.stream()).toList());
    }
}
