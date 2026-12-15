package com.openlab.qualitos.core.offboarding.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OffboardingJpaRepository extends JpaRepository<OffboardingJpaEntity, UUID> {

    Optional<OffboardingJpaEntity> findByTargetTenantId(UUID targetTenantId);
}
