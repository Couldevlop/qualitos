package com.openlab.qualitos.quality.standards.suggestion.domain;

/**
 * Une cible que le catalogue relie à la preuve, le lien qui l'y relie et son indice.
 *
 * @param source ce que le lien nomme du côté de la preuve : sa clause, ou son exigence
 */
public record Candidate(ClauseKey source, ClauseKey target, CatalogueLinkType type, int confidence) {
}
