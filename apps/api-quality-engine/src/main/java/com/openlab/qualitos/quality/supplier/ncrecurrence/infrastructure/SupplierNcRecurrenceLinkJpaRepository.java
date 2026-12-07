package com.openlab.qualitos.quality.supplier.ncrecurrence.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SupplierNcRecurrenceLinkJpaRepository
        extends JpaRepository<SupplierNcRecurrenceLinkJpaEntity, UUID> {

    List<SupplierNcRecurrenceLinkJpaEntity>
        findByTenantIdAndNcIdOrderByDeclaredAtAsc(UUID tenantId, UUID ncId);

    List<SupplierNcRecurrenceLinkJpaEntity>
        findByTenantIdAndPreviousNcIdOrderByDeclaredAtAsc(UUID tenantId, UUID previousNcId);
}
