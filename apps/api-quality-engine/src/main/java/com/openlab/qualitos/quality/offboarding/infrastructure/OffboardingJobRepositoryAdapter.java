package com.openlab.qualitos.quality.offboarding.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.openlab.qualitos.quality.offboarding.domain.ExportReceipt;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingJob;
import com.openlab.qualitos.quality.offboarding.domain.OffboardingJobRepository;
import com.openlab.qualitos.quality.offboarding.domain.PurgeReport;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Réalise le port de persistance. Le résultat d'un travail (reçu d'export ou
 * rapport d'effacement) est rangé en JSON : il n'est relu que par ce même
 * adaptateur, et une colonne par compteur de table n'aurait pas de sens pour
 * un schéma dont les tables se découvrent.
 */
public class OffboardingJobRepositoryAdapter implements OffboardingJobRepository {

    private final OffboardingJobJpaRepository repository;
    private final ObjectMapper json;

    public OffboardingJobRepositoryAdapter(OffboardingJobJpaRepository repository, ObjectMapper json) {
        this.repository = repository;
        this.json = json;
    }

    @Override
    public OffboardingJob save(OffboardingJob job) {
        repository.save(toEntity(job));
        return job;
    }

    @Override
    public Optional<OffboardingJob> findLatest(UUID targetTenantId, OffboardingJob.Kind kind) {
        return repository.findFirstByTargetTenantIdAndKindOrderByStartedAtDesc(targetTenantId, kind.name())
                .map(this::toDomain);
    }

    @Override
    public List<OffboardingJob> findRunning() {
        return repository.findByStatus(OffboardingJob.Status.RUNNING.name()).stream().map(this::toDomain).toList();
    }

    OffboardingJobJpaEntity toEntity(OffboardingJob job) {
        Object result = job.kind() == OffboardingJob.Kind.EXPORT ? job.export() : job.purge();
        return new OffboardingJobJpaEntity(job.id(), job.targetTenantId(), job.kind().name(), job.status().name(),
                job.actor(), job.startedAt(), job.finishedAt(), job.failureReason(),
                result == null ? null : write(result));
    }

    OffboardingJob toDomain(OffboardingJobJpaEntity e) {
        OffboardingJob.Kind kind = OffboardingJob.Kind.valueOf(e.getKind());
        ExportReceipt export = null;
        PurgeReport purge = null;
        if (e.getResultJson() != null) {
            if (kind == OffboardingJob.Kind.EXPORT) {
                export = read(e.getResultJson(), ExportReceipt.class);
            } else {
                purge = read(e.getResultJson(), PurgeReport.class);
            }
        }
        return OffboardingJob.restore(e.getId(), e.getTargetTenantId(), kind, e.getActor(), e.getStartedAt(),
                OffboardingJob.Status.valueOf(e.getStatus()), e.getFinishedAt(), e.getFailureReason(), export, purge);
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("résultat de travail illisible en JSON", ex);
        }
    }

    private <T> T read(String value, Class<T> type) {
        try {
            return json.readValue(value, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("résultat de travail illisible en JSON", ex);
        }
    }
}
