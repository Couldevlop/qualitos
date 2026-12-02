package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import com.openlab.qualitos.quality.nonconformity.recurrence.application.ActorProvider;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.NcManufacturingPort;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.RecurrenceService;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.SimilarNcPort;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.TenantProvider;
import com.openlab.qualitos.quality.nonconformity.recurrence.domain.RecurrenceLinkRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Branche le service de recidive.
 *
 * <p>Declare ici et non annote {@code @Service} : la couche application ne
 * connait pas Spring, et c'est l'invariant que l'ArchUnit du depot tient pour
 * les modules en quatre couches (CLAUDE.md §18.3).
 */
@Configuration
public class NcRecurrenceBeanConfiguration {

    @Bean
    public RecurrenceService ncRecurrenceService(
            SimilarNcPort similarNcs,
            RecurrenceLinkRepository links,
            NcManufacturingPort manufacturing,
            @Qualifier("ncRecurrenceTenantContextProvider") TenantProvider tenantProvider,
            @Qualifier("ncRecurrenceActorContextProvider") ActorProvider actorProvider,
            Clock clock) {
        return new RecurrenceService(similarNcs, links, manufacturing,
                tenantProvider, actorProvider, clock);
    }
}
