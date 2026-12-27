package com.openlab.qualitos.quality.pdca.infrastructure;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PdcaStepJpaRepository extends JpaRepository<PdcaStepJpaEntity, UUID> {

    /** L'étape sous verrou d'écriture : deux dépôts simultanés ne dépassent pas le plafond. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from PdcaStepJpaEntity s where s.id = :id and s.cycle.tenantId = :tenantId")
    Optional<PdcaStepJpaEntity> findForUpdate(@Param("id") UUID id, @Param("tenantId") UUID tenantId);
}
