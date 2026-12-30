package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.standards.suggestion.application.EvidenceAnalysisService;
import com.openlab.qualitos.quality.standards.suggestion.application.EvidenceSuggestionService;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalPorts;
import com.openlab.qualitos.quality.standards.suggestion.application.RequirementProposalService;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClausePorts;
import com.openlab.qualitos.quality.standards.suggestion.application.SharedClauseService;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceAnalysisRepository;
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

    @Bean
    public RequirementProposalService requirementProposalService(
            StandardsHubAdapter standardsHub,
            SuggestionPorts.DocumentContentReader documents,
            RequirementProposalPorts.FileTextReader files,
            RequirementProposalPorts.RequirementRanker ranker) {
        return new RequirementProposalService(standardsHub, documents, files, ranker);
    }

    @Bean
    public SharedClauseService sharedClauseService(
            StandardsHubAdapter standardsHub,
            SuggestionPorts.CatalogueLinks catalogue,
            SharedClausePorts.ReciprocalMatcher matcher,
            SuggestionPorts.ActorProvider suggestionActorProvider) {
        return new SharedClauseService(standardsHub, standardsHub, standardsHub, catalogue, matcher, standardsHub,
                suggestionActorProvider);
    }

    /** Le fil de fond des analyses ; arrêté avec le contexte, sans attendre l'IA. */
    @Bean(destroyMethod = "shutdown")
    public BackgroundAnalysisExecutor evidenceAnalysisExecutor() {
        return new BackgroundAnalysisExecutor();
    }

    @Bean
    public EvidenceAnalysisService evidenceAnalysisService(
            EvidenceSuggestionService suggestions,
            EvidenceAnalysisRepository analyses,
            StandardsHubAdapter standardsHub,
            BackgroundAnalysisExecutor evidenceAnalysisExecutor,
            SuggestionPorts.TenantProvider suggestionTenantProvider,
            SuggestionPorts.ActorProvider suggestionActorProvider,
            Clock clock) {
        return new EvidenceAnalysisService(suggestions, analyses, standardsHub, evidenceAnalysisExecutor,
                suggestionTenantProvider, suggestionActorProvider, clock);
    }
}
