package com.openlab.qualitos.quality.standards.suggestion.domain;

/**
 * Une ligne du catalogue de correspondances : une clause, une autre, le lien qui les unit
 * et l'indice de confiance que le catalogue donne à ce lien (0 à 100).
 */
public record CatalogueLink(ClauseKey source, ClauseKey target, CatalogueLinkType type, int confidence) {

    public CatalogueLink {
        if (source == null || target == null || type == null) {
            throw new IllegalArgumentException("Un lien du catalogue a une source, une cible et un type");
        }
        if (confidence < 0 || confidence > 100) {
            throw new IllegalArgumentException("L'indice d'un lien du catalogue va de 0 à 100");
        }
    }
}
