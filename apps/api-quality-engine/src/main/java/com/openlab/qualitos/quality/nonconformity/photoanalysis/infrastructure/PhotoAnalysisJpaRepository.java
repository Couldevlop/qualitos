package com.openlab.qualitos.quality.nonconformity.photoanalysis.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PhotoAnalysisJpaRepository extends JpaRepository<PhotoAnalysisJpaEntity, UUID> {

    Optional<PhotoAnalysisJpaEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<PhotoAnalysisJpaEntity> findFirstByTenantIdAndPhotoIdAndStatus(UUID tenantId, UUID photoId,
                                                                            String status);

    List<PhotoAnalysisJpaEntity> findByTenantIdAndNcIdOrderByStartedAtDesc(UUID tenantId, UUID ncId);
}
