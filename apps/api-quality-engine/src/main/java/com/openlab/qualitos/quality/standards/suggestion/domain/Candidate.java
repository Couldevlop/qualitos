package com.openlab.qualitos.quality.standards.suggestion.domain;

/** Une clause cible que le catalogue relie à la clause de la preuve, le lien qui l'y relie et son indice. */
public record Candidate(ClauseKey target, CatalogueLinkType type, int confidence) {
}
