package com.openlab.qualitos.quality.standards.suggestion.domain;

/** Une décision que l'état de la suggestion, ou de ce qu'elle désigne, ne permet plus. */
public class SuggestionStateException extends RuntimeException {

    public SuggestionStateException(String message) {
        super(message);
    }
}
