package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EvidenceSuggestionJpaRepository extends JpaRepository<EvidenceSuggestionJpaEntity, UUID> {

    Optional<EvidenceSuggestionJpaEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    List<EvidenceSuggestionJpaEntity> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);

    boolean existsByTenantIdAndSourceEvidenceIdAndTargetStandardCodeAndTargetClauseCode(
            UUID tenantId, UUID sourceEvidenceId, String targetStandardCode, String targetClauseCode);
}
