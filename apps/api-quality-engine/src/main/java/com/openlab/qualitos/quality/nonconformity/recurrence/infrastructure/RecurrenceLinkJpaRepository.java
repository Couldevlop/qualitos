package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RecurrenceLinkJpaRepository extends JpaRepository<RecurrenceLinkJpaEntity, UUID> {

    List<RecurrenceLinkJpaEntity> findByTenantIdAndNcIdOrderByDeclaredAtAsc(UUID tenantId, UUID ncId);

    List<RecurrenceLinkJpaEntity> findByTenantIdAndPreviousNcIdOrderByDeclaredAtAsc(
            UUID tenantId, UUID previousNcId);

    List<RecurrenceLinkJpaEntity> findByTenantIdAndNcIdAndPreviousNcIdIn(
            UUID tenantId, UUID ncId, List<UUID> previousNcIds);
}
