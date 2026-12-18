package com.openlab.qualitos.quality.procedure.infrastructure.grounding;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** Le registre des versions GED versées (ou en échec) au corpus RAG. */
public interface ProcedureRagIngestionJpaRepository extends JpaRepository<ProcedureRagIngestionJpaEntity, UUID> {

    Optional<ProcedureRagIngestionJpaEntity> findByTenantIdAndDocumentVersionId(UUID tenantId,
                                                                               UUID documentVersionId);
}
