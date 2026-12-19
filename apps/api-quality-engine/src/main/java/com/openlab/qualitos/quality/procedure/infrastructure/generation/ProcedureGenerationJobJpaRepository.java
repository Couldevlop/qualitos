package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Les lignes {@code procedure_generation_jobs}, toujours lues avec le client. */
public interface ProcedureGenerationJobJpaRepository extends JpaRepository<ProcedureGenerationJobJpaEntity, UUID> {

    Optional<ProcedureGenerationJobJpaEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<ProcedureGenerationJobJpaEntity> findByTenantIdAndRequestedByAndStatus(UUID tenantId,
                                                                                  UUID requestedBy,
                                                                                  String status);

    /** Les tâches en cours dont l'échéance est passée passent en échec, en une instruction. */
    @Modifying(clearAutomatically = true)
    @Query("update ProcedureGenerationJobJpaEntity j set j.status = :failed, j.errorType = :type, "
            + "j.errorStatus = :status, j.errorDetail = :detail, j.finishedAt = :now, "
            + "j.lockVersion = j.lockVersion + 1 where j.status = :running and j.deadlineAt < :now")
    int failOverdue(@Param("running") String running, @Param("failed") String failed, @Param("type") String type,
                    @Param("status") int status, @Param("detail") String detail, @Param("now") Instant now);
}
