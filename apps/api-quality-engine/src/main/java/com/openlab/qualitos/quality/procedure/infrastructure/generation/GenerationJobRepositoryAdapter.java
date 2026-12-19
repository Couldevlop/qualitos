package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.procedure.domain.GenerationAlreadyRunningException;
import com.openlab.qualitos.quality.procedure.domain.GenerationFailure;
import com.openlab.qualitos.quality.procedure.domain.GenerationJob;
import com.openlab.qualitos.quality.procedure.domain.GenerationJobRepository;
import com.openlab.qualitos.quality.procedure.domain.GenerationStatus;
import com.openlab.qualitos.quality.procedure.domain.ProcedureStateException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Réalise le port des générations. Deux refus de la base se traduisent en refus du
 * domaine : l'index unique partiel (une tâche en cours par demandeur) en
 * {@link GenerationAlreadyRunningException}, le verrou optimiste en
 * {@link ProcedureStateException}.
 */
public class GenerationJobRepositoryAdapter implements GenerationJobRepository {

    static final String CONFLICT = "La génération a changé entre-temps.";

    private final ProcedureGenerationJobJpaRepository jpa;

    public GenerationJobRepositoryAdapter(ProcedureGenerationJobJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public GenerationJob save(GenerationJob job) {
        ProcedureGenerationJobJpaEntity e = jpa.findByIdAndTenantId(job.id(), job.tenantId()).orElse(null);
        boolean fresh = e == null;
        if (fresh) {
            e = new ProcedureGenerationJobJpaEntity();
            e.setId(job.id());
            e.setTenantId(job.tenantId());
            e.setRequestedBy(job.requestedBy());
            e.setStartedAt(job.startedAt());
            e.setDeadlineAt(job.deadline());
        } else if (!Objects.equals(e.getLockVersion(), job.lockVersion())) {
            throw new ProcedureStateException(CONFLICT);
        }
        e.setStatus(job.status().name());
        e.setProcedureId(job.procedureId());
        GenerationFailure f = job.failure();
        e.setErrorType(f == null ? null : f.type());
        e.setErrorStatus(f == null ? null : f.status());
        e.setErrorDetail(f == null ? null : f.detail());
        e.setFinishedAt(job.finishedAt());
        try {
            return toDomain(jpa.saveAndFlush(e));
        } catch (OptimisticLockingFailureException ex) {
            throw new ProcedureStateException(CONFLICT);
        } catch (DataIntegrityViolationException ex) {
            if (fresh) {
                // L'index unique partiel : une autre demande du même compte vient d'entrer.
                throw new GenerationAlreadyRunningException();
            }
            throw ex;
        }
    }

    @Override
    public Optional<GenerationJob> findById(UUID tenantId, UUID id) {
        return jpa.findByIdAndTenantId(id, tenantId).map(GenerationJobRepositoryAdapter::toDomain);
    }

    @Override
    public Optional<GenerationJob> findRunning(UUID tenantId, UUID requestedBy) {
        return jpa.findByTenantIdAndRequestedByAndStatus(tenantId, requestedBy, GenerationStatus.EN_COURS.name())
                .map(GenerationJobRepositoryAdapter::toDomain);
    }

    @Override
    public int failOverdue(Instant now) {
        GenerationFailure f = GenerationFailure.INTERRUPTED;
        return jpa.failOverdue(GenerationStatus.EN_COURS.name(), GenerationStatus.ECHEC.name(), f.type(),
                f.status(), f.detail(), now);
    }

    static GenerationJob toDomain(ProcedureGenerationJobJpaEntity e) {
        GenerationFailure failure = e.getErrorType() == null ? null
                : new GenerationFailure(e.getErrorType(), e.getErrorStatus() == null ? 0 : e.getErrorStatus(),
                        e.getErrorDetail());
        return GenerationJob.restore(e.getId(), e.getTenantId(), e.getRequestedBy(),
                GenerationStatus.valueOf(e.getStatus()), e.getProcedureId(), failure, e.getStartedAt(),
                e.getDeadlineAt(), e.getFinishedAt(), e.getLockVersion() == null ? 0 : e.getLockVersion());
    }
}
