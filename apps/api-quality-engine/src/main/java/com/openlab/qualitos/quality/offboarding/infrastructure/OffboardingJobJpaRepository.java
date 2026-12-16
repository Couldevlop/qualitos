package com.openlab.qualitos.quality.offboarding.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OffboardingJobJpaRepository extends JpaRepository<OffboardingJobJpaEntity, UUID> {

    Optional<OffboardingJobJpaEntity> findFirstByTargetTenantIdAndKindOrderByStartedAtDesc(UUID targetTenantId,
                                                                                         String kind);

    List<OffboardingJobJpaEntity> findByStatus(String status);
}
