package com.openlab.qualitos.quality.pdca.infrastructure;

import com.openlab.qualitos.quality.pdca.domain.PdcaStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PdcaCycleJpaRepository extends JpaRepository<PdcaCycleJpaEntity, UUID> {

    Page<PdcaCycleJpaEntity> findByTenantId(UUID tenantId, Pageable pageable);

    Page<PdcaCycleJpaEntity> findByTenantIdAndStatus(UUID tenantId, PdcaStatus status, Pageable pageable);

    Optional<PdcaCycleJpaEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByIdAndTenantId(UUID id, UUID tenantId);
}
