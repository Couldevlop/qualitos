package com.openlab.qualitos.quality.docs.sealed.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SealedApprovalJpaRepository extends JpaRepository<SealedApprovalJpaEntity, UUID> {

    boolean existsByTenantIdAndDocumentVersionId(UUID tenantId, UUID documentVersionId);

    List<SealedApprovalJpaEntity> findByTenantIdAndDocumentIdOrderByVersionNumberDesc(UUID tenantId,
                                                                                    UUID documentId);
}
