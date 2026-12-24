package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.ims.domain.model.ClauseMapping;
import com.openlab.qualitos.quality.ims.domain.model.ClauseRef;
import com.openlab.qualitos.quality.ims.domain.port.ClauseMappingRepository;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLink;
import com.openlab.qualitos.quality.standards.suggestion.domain.CatalogueLinkType;
import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Le catalogue de correspondances de la co-couverture IMS (V53), lu par le port
 * du module IMS. Un lien « Cite » ne couvre rien : il est écarté ici.
 */
@Component
public class CatalogueLinksAdapter implements SuggestionPorts.CatalogueLinks {

    private final ClauseMappingRepository mappings;

    public CatalogueLinksAdapter(ClauseMappingRepository mappings) {
        this.mappings = mappings;
    }

    @Override
    public List<CatalogueLink> linksAmong(Set<String> standardCodes) {
        if (standardCodes.isEmpty()) {
            return List.of();
        }
        return mappings.findMappingsBetween(List.copyOf(standardCodes)).stream()
                .map(CatalogueLinksAdapter::toLink)
                .flatMap(Optional::stream)
                .toList();
    }

    static Optional<CatalogueLink> toLink(ClauseMapping m) {
        CatalogueLinkType type = switch (m.relationType()) {
            case EQUIVALENT -> CatalogueLinkType.EQUIVALENT;
            case COVERS -> CatalogueLinkType.COVERS;
            case RELATED -> CatalogueLinkType.RELATED;
            case REFERENCES -> null;
        };
        return type == null ? Optional.empty()
                : Optional.of(new CatalogueLink(key(m.source()), key(m.target()), type, m.confidence()));
    }

    private static ClauseKey key(ClauseRef ref) {
        return new ClauseKey(ref.standardCode(), ref.clauseCode());
    }
}
