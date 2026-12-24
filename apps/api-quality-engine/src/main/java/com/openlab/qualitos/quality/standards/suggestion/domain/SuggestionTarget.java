package com.openlab.qualitos.quality.standards.suggestion.domain;

import java.util.UUID;

/**
 * La clause visée : l'adoption de sa norme par le client, la clause, et le lien du catalogue.
 *
 * @param linkConfidence l'indice de confiance du lien au catalogue (0 à 100), figé au moment de
 *                       l'analyse ; nul pour une suggestion née avant qu'il soit gardé
 */
public record SuggestionTarget(UUID adoptionId, ClauseKey clause, CatalogueLinkType linkType,
                               Integer linkConfidence) {

    public SuggestionTarget {
        if (adoptionId == null || clause == null || linkType == null) {
            throw new IllegalArgumentException("La cible d'une suggestion est complète ou n'est pas");
        }
        if (linkConfidence != null && (linkConfidence < 0 || linkConfidence > 100)) {
            throw new IllegalArgumentException("L'indice d'un lien du catalogue va de 0 à 100");
        }
    }
}
