package com.openlab.qualitos.quality.supplier.ncrecurrence.infrastructure;

import com.openlab.qualitos.quality.supplier.ncrecurrence.application.SupplierNcRecurrenceLinkPort;
import com.openlab.qualitos.quality.supplier.ncrecurrence.application.SupplierNcRecurrenceService;
import com.openlab.qualitos.quality.supplier.ncrecurrence.application.SupplierRecurrenceActorProvider;
import com.openlab.qualitos.quality.supplier.ncrecurrence.application.SupplierRecurrenceTenantProvider;
import com.openlab.qualitos.quality.supplier.ncrecurrence.domain.SupplierSimilarNcRepository;
import jakarta.persistence.EntityManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Le câblage, et lui seul : c'est la couche d'infrastructure qui connaît Spring,
 * pas le domaine ni l'application (§18.3).
 */
@Configuration
public class SupplierNcRecurrenceBeanConfiguration {

    @Bean
    public SupplierSimilarNcRepository supplierSimilarNcRepository(EntityManager em) {
        return new SupplierSimilarNcJpaAdapter(em);
    }

    @Bean
    public SupplierNcRecurrenceLinkPort supplierNcRecurrenceLinkPort(
            SupplierNcRecurrenceLinkJpaRepository repository, EntityManager em) {
        return new SupplierNcRecurrenceLinkAdapter(repository, em);
    }

    @Bean
    public SupplierRecurrenceTenantProvider supplierRecurrenceTenantProvider() {
        return new SupplierRecurrenceTenantContextProvider();
    }

    @Bean
    public SupplierRecurrenceActorProvider supplierRecurrenceActorProvider() {
        return new SupplierRecurrenceActorContextProvider();
    }

    @Bean
    public SupplierNcRecurrenceService supplierNcRecurrenceService(
            SupplierSimilarNcRepository similar, SupplierNcRecurrenceLinkPort links,
            SupplierRecurrenceTenantProvider tenants, SupplierRecurrenceActorProvider actors,
            Clock clock) {
        return new SupplierNcRecurrenceService(similar, links, tenants, actors, clock);
    }
}
