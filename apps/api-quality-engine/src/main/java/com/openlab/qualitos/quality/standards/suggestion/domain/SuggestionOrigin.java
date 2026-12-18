package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.util.UUID;

/** La preuve d'où part la suggestion : la ligne de preuve, son adoption, sa clause et le document. */
public record SuggestionOrigin(UUID evidenceId, UUID adoptionId, ClauseKey clause, DocumentRef document) {

    public SuggestionOrigin {
        if (evidenceId == null || adoptionId == null || clause == null || document == null) {
            throw new IllegalArgumentException("L'origine d'une suggestion est complète ou n'est pas");
        }
    }
}
