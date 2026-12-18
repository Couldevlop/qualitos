package com.openlab.qualitos.quality.standards.suggestion.domain;

/** Une ligne du catalogue de correspondances : une clause, une autre, et le lien qui les unit. */
public record CatalogueLink(ClauseKey source, ClauseKey target, CatalogueLinkType type) {

    public CatalogueLink {
        if (source == null || target == null || type == null) {
            throw new IllegalArgumentException("Un lien du catalogue a une source, une cible et un type");
        }
    }
}
