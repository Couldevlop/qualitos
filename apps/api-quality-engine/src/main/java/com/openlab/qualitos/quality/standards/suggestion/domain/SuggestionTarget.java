package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.util.UUID;

/** La clause visée : l'adoption de sa norme par le client, la clause, et le lien du catalogue. */
public record SuggestionTarget(UUID adoptionId, ClauseKey clause, CatalogueLinkType linkType) {

    public SuggestionTarget {
        if (adoptionId == null || clause == null || linkType == null) {
            throw new IllegalArgumentException("La cible d'une suggestion est complète ou n'est pas");
        }
    }
}
