package com.openlab.qualitos.core.partnerbranding.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface EngagementCoBrandingJpaRepository extends JpaRepository<EngagementCoBrandingJpaEntity, UUID> {

    List<EngagementCoBrandingJpaEntity> findByTenantId(UUID tenantId);
}
