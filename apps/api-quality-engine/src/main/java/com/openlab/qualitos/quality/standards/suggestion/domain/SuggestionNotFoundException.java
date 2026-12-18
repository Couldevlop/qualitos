package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.util.UUID;

/** Suggestion, ou preuve d'origine, inconnue ou d'un autre client : les deux répondent de même. */
public class SuggestionNotFoundException extends RuntimeException {

    public SuggestionNotFoundException(String what, UUID id) {
        super(what + " introuvable : " + id);
    }
}
