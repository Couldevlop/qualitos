package com.openlab.qualitos.quality.standards.suggestion.domain;

/**
 * Où en est une suggestion. Seules les acceptations ont produit des preuves ;
 * une suggestion en attente n'entre dans aucun calcul de conformité.
 */
public enum SuggestionStatus {
    /** « Suggéré » : en attente d'une décision humaine. */
    PENDING,
    ACCEPTED,
    ACCEPTED_PARTIAL,
    REFUSED,
    /** Lien du catalogue seulement « Liée » : signalé, jamais proposé. */
    NOT_PROPOSED
}
