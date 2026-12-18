package com.openlab.qualitos.quality.standards.suggestion.domain;

/** Le verdict de l'IA sur une clause cible : convient, partiel ou ne convient pas. */
public enum SuggestionVerdict {
    FITS,
    PARTIAL,
    /** Ne devient jamais une suggestion : rien n'est proposé quand le document ne répond pas. */
    DOES_NOT_FIT
}
