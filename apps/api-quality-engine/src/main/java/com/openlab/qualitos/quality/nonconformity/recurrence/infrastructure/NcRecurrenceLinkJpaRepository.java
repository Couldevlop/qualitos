package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface NcRecurrenceLinkJpaRepository extends JpaRepository<NcRecurrenceLinkJpaEntity, UUID> {

    List<NcRecurrenceLinkJpaEntity> findByTenantIdAndNcIdOrderByDeclaredAtAsc(UUID tenantId, UUID ncId);

    List<NcRecurrenceLinkJpaEntity> findByTenantIdAndPreviousNcIdOrderByDeclaredAtAsc(
            UUID tenantId, UUID previousNcId);

    boolean existsByTenantIdAndNcIdAndPreviousNcId(UUID tenantId, UUID ncId, UUID previousNcId);
}
