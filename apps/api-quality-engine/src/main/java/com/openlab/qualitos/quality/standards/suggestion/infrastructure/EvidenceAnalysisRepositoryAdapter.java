package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisFailure;
import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisOutcome;
import com.openlab.qualitos.quality.standards.suggestion.domain.AnalysisStatus;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceAnalysis;
import com.openlab.qualitos.quality.standards.suggestion.domain.EvidenceAnalysisRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptateur JPA du port {@link EvidenceAnalysisRepository}. L'analyse ne tient pas de
 * transaction (elle attend l'IA) : chaque écriture est la sienne, et elle est validée
 * avant que le fil de fond ne relise la ligne.
 */
@Component
public class EvidenceAnalysisRepositoryAdapter implements EvidenceAnalysisRepository {

    private static final String RUNNING = AnalysisStatus.RUNNING.name();

    private final EvidenceAnalysisJpaRepository jpa;

    public EvidenceAnalysisRepositoryAdapter(EvidenceAnalysisJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public EvidenceAnalysis save(EvidenceAnalysis a) {
        EvidenceAnalysisJpaEntity e = jpa.findById(a.getId()).orElseGet(EvidenceAnalysisJpaEntity::new);
        if (e.getTenantId() != null && !e.getTenantId().equals(a.getTenantId())) {
            throw new IllegalStateException("Écriture refusée : l'analyse appartient à un autre client");
        }
        e.setId(a.getId());
        e.setTenantId(a.getTenantId());
        e.setAdoptionId(a.getAdoptionId());
        e.setEvidenceId(a.getEvidenceId());
        e.setRequestedBy(a.getRequestedBy());
        e.setStatus(a.getStatus().name());
        e.setOutcome(a.getOutcome() == null ? null : a.getOutcome().name());
        e.setProposed(a.getProposed());
        e.setTooWeak(a.getTooWeak());
        e.setFailure(a.getFailure() == null ? null : a.getFailure().name());
        e.setStartedAt(a.getStartedAt());
        e.setFinishedAt(a.getFinishedAt());
        return toDomain(jpa.saveAndFlush(e));
    }

    @Override
    public Optional<EvidenceAnalysis> findById(UUID tenantId, UUID id) {
        return jpa.findByIdAndTenantId(id, tenantId).map(EvidenceAnalysisRepositoryAdapter::toDomain);
    }

    @Override
    public Optional<EvidenceAnalysis> findRunning(UUID tenantId, UUID evidenceId) {
        return jpa.findFirstByTenantIdAndEvidenceIdAndStatus(tenantId, evidenceId, RUNNING)
                .map(EvidenceAnalysisRepositoryAdapter::toDomain);
    }

    @Override
    public List<EvidenceAnalysis> findRunningByAdoption(UUID tenantId, UUID adoptionId) {
        return jpa.findByTenantIdAndAdoptionIdAndStatusOrderByStartedAtDesc(tenantId, adoptionId, RUNNING).stream()
                .map(EvidenceAnalysisRepositoryAdapter::toDomain)
                .toList();
    }

    static EvidenceAnalysis toDomain(EvidenceAnalysisJpaEntity e) {
        return EvidenceAnalysis.rehydrate(e.getId(), e.getTenantId(), e.getAdoptionId(), e.getEvidenceId(),
                e.getRequestedBy(), e.getStartedAt(), AnalysisStatus.valueOf(e.getStatus()),
                e.getOutcome() == null ? null : AnalysisOutcome.valueOf(e.getOutcome()),
                e.getProposed(), e.getTooWeak(),
                e.getFailure() == null ? null : AnalysisFailure.valueOf(e.getFailure()),
                e.getFinishedAt());
    }
}
