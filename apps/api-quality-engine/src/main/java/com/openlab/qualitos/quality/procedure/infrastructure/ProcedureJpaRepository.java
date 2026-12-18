package com.openlab.qualitos.quality.procedure.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Les lignes {@code procedures}, toujours lues avec le client. */
public interface ProcedureJpaRepository extends JpaRepository<ProcedureJpaEntity, UUID> {

    Optional<ProcedureJpaEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    List<ProcedureJpaEntity> findByTenantIdOrderByUpdatedAtDesc(UUID tenantId);

    /** Les codes du client qui commencent par un préfixe (« PR-QUA- »). */
    @Query("select p.code from ProcedureJpaEntity p where p.tenantId = :tenantId and p.code like :prefix")
    List<String> findCodesLike(@Param("tenantId") UUID tenantId, @Param("prefix") String likePattern);
}
