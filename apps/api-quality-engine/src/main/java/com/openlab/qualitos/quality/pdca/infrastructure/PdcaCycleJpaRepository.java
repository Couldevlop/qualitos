package com.openlab.qualitos.quality.pdca.infrastructure;

import com.openlab.qualitos.quality.pdca.domain.PdcaStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PdcaCycleJpaRepository extends JpaRepository<PdcaCycleJpaEntity, UUID> {

    Page<PdcaCycleJpaEntity> findByTenantId(UUID tenantId, Pageable pageable);

    Page<PdcaCycleJpaEntity> findByTenantIdAndStatus(UUID tenantId, PdcaStatus status, Pageable pageable);

    Optional<PdcaCycleJpaEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from PdcaCycleJpaEntity c where c.id = :id and c.tenantId = :tenantId")
    Optional<PdcaCycleJpaEntity> findForUpdate(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    boolean existsByIdAndTenantId(UUID id, UUID tenantId);
}
