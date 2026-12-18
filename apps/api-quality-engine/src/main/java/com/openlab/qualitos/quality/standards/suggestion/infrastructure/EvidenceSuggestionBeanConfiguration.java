package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.standards.suggestion.application.EvidenceSuggestionService;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceSuggestionRepository;
import com.openlab.qualitos.quality.standards.suggestion.domain.UnproposedAnalysisRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** Câblage du module : le cas d'usage est une classe simple, construite ici. */
@Configuration
public class EvidenceSuggestionBeanConfiguration {

    @Bean
    @SuppressWarnings("java:S107")
    public EvidenceSuggestionService evidenceSuggestionService(
            EvidenceSuggestionRepository repository,
            UnproposedAnalysisRepository unproposed,
            StandardsHubAdapter standardsHub,
            SuggestionPorts.CatalogueLinks catalogue,
            SuggestionPorts.DocumentContentReader documents,
            SuggestionPorts.EvidenceAssessor assessor,
            SuggestionPorts.AuditTrail audit,
            SuggestionPorts.TenantProvider suggestionTenantProvider,
            SuggestionPorts.ActorProvider suggestionActorProvider,
            Clock clock) {
        return new EvidenceSuggestionService(repository, unproposed, standardsHub, standardsHub, catalogue, documents,
                assessor, standardsHub, audit, suggestionTenantProvider, suggestionActorProvider, clock);
    }
}
