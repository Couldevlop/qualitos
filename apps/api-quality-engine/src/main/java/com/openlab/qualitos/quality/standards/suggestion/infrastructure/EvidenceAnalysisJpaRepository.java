package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EvidenceAnalysisJpaRepository extends JpaRepository<EvidenceAnalysisJpaEntity, UUID> {

    Optional<EvidenceAnalysisJpaEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<EvidenceAnalysisJpaEntity> findFirstByTenantIdAndEvidenceIdAndStatus(UUID tenantId, UUID evidenceId,
                                                                                  String status);

    List<EvidenceAnalysisJpaEntity> findByTenantIdAndAdoptionIdAndStatusOrderByStartedAtDesc(UUID tenantId,
                                                                                             UUID adoptionId,
                                                                                             String status);
}
