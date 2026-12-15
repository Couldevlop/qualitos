package com.openlab.qualitos.core.offboarding.infrastructure;

import com.openlab.qualitos.core.tenant.TenantRepository;
import com.openlab.qualitos.core.tenant.TenantService;
import com.openlab.qualitos.core.offboarding.application.OffboardingPorts;

import java.util.Optional;
import java.util.UUID;

/** L'annuaire des clients d'api-core ; la désactivation passe par le service, qui la journalise. */
public class TenantsAdapter implements OffboardingPorts.Tenants {

    private final TenantRepository repository;
    private final TenantService service;

    public TenantsAdapter(TenantRepository repository, TenantService service) {
        this.repository = repository;
        this.service = service;
    }

    @Override
    public Optional<OffboardingPorts.TenantFacts> find(UUID tenantId) {
        return repository.findById(tenantId)
                .map(t -> new OffboardingPorts.TenantFacts(t.getId(), t.getName(), t.getSlug(), t.isActive()));
    }

    @Override
    public void deactivate(UUID tenantId) {
        service.deactivate(tenantId);
    }
}
