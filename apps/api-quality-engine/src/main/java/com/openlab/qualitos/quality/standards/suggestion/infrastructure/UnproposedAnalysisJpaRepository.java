package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface UnproposedAnalysisJpaRepository extends JpaRepository<UnproposedAnalysisJpaEntity, UUID> {

    boolean existsByTenantIdAndSourceEvidenceIdAndTargetStandardCodeAndTargetClauseCodeAndDocumentVersionId(
            UUID tenantId, UUID sourceEvidenceId, String targetStandardCode, String targetClauseCode,
            UUID documentVersionId);
}
