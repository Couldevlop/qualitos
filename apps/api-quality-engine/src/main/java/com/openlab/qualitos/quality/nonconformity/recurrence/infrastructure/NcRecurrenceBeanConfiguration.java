package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import com.openlab.qualitos.quality.capa.CapaCaseRepository;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceLinkPort;
import com.openlab.qualitos.quality.authz.application.RecordScope;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcRecurrenceService;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcSummaryPort;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.RecurrenceActorProvider;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.RecurrenceScopeProvider;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.RecurrenceTenantProvider;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.SimilarNcRepository;
import jakarta.persistence.EntityManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Le câblage du module, en un seul endroit.
 *
 * <p>Ni le domaine ni l'application ne portent d'annotation de cadre (§18.3 #5) :
 * ce sont des classes simples, assemblées ici.
 */
@Configuration
public class NcRecurrenceBeanConfiguration {

    @Bean
    public SimilarNcRepository similarNcRepository(EntityManager em) {
        return new SimilarNcJpaAdapter(em);
    }

    @Bean
    public NcRecurrenceLinkPort ncRecurrenceLinkPort(NcRecurrenceLinkJpaRepository repository,
                                                     EntityManager em) {
        return new NcRecurrenceLinkAdapter(repository, em);
    }

    @Bean
    public NcSummaryPort ncRecurrenceSummaryPort(EntityManager em, CapaCaseRepository capas) {
        return new NcSummaryJpaAdapter(em, capas);
    }

    @Bean
    public RecurrenceTenantProvider ncRecurrenceTenantProvider() {
        return new RecurrenceTenantContextProvider();
    }

    @Bean
    public RecurrenceActorProvider ncRecurrenceActorProvider() {
        return new RecurrenceActorContextProvider();
    }

    @Bean
    public RecurrenceScopeProvider ncRecurrenceScopeProvider(RecordScope scope) {
        return new RecordScopeRecurrenceProvider(scope);
    }

    @Bean
    public NcRecurrenceService ncRecurrenceService(SimilarNcRepository similar,
                                                   NcRecurrenceLinkPort links,
                                                   NcSummaryPort summaries,
                                                   RecurrenceTenantProvider tenants,
                                                   RecurrenceActorProvider actors,
                                                   RecurrenceScopeProvider scopes,
                                                   Clock clock) {
        return new NcRecurrenceService(similar, links, summaries, tenants, actors, scopes, clock);
    }
}
