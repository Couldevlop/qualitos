package com.openlab.qualitos.quality.standards.suggestion.domain;

/** Une clause cible que le catalogue relie à la clause de la preuve, et le lien qui l'y relie. */
public record Candidate(ClauseKey target, CatalogueLinkType type) {
}
