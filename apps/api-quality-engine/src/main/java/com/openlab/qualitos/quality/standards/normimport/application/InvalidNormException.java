package com.openlab.qualitos.quality.standards.normimport.application;

import com.openlab.qualitos.quality.standards.normimport.domain.ImportIssue;

import java.util.List;

/** Le classeur porte des erreurs : rien n'a été enregistré. */
public class InvalidNormException extends RuntimeException {

    private final transient List<ImportIssue> issues;

    public InvalidNormException(List<ImportIssue> issues) {
        super("Le classeur contient des erreurs : aucune norme n'a été importée");
        this.issues = List.copyOf(issues);
    }

    public List<ImportIssue> issues() {
        return issues;
    }
}
