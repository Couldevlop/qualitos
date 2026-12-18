package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.standards.suggestion.domain.ClauseKey;
import com.openlab.qualitos.quality.standards.suggestion.domain.UnproposedAnalysisRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Adaptateur JPA du port {@link UnproposedAnalysisRepository}. L'analyse ne tient
 * pas de transaction (elle attend l'IA) : chaque écriture est la sienne, et celle
 * qu'une analyse simultanée a déjà posée est simplement ignorée.
 */
@Component
public class UnproposedAnalysisRepositoryAdapter implements UnproposedAnalysisRepository {

    private final UnproposedAnalysisJpaRepository jpa;

    public UnproposedAnalysisRepositoryAdapter(UnproposedAnalysisJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public boolean exists(UUID tenantId, UUID sourceEvidenceId, ClauseKey target, UUID documentVersionId) {
        return jpa.existsByTenantIdAndSourceEvidenceIdAndTargetStandardCodeAndTargetClauseCodeAndDocumentVersionId(
                tenantId, sourceEvidenceId, target.standardCode(), target.clauseCode(), documentVersionId);
    }

    @Override
    public void record(UUID tenantId, UUID sourceEvidenceId, ClauseKey target, UUID documentVersionId,
                       Instant at) {
        if (exists(tenantId, sourceEvidenceId, target, documentVersionId)) {
            return;
        }
        UnproposedAnalysisJpaEntity e = new UnproposedAnalysisJpaEntity();
        e.setId(UUID.randomUUID());
        e.setTenantId(tenantId);
        e.setSourceEvidenceId(sourceEvidenceId);
        e.setTargetStandardCode(target.standardCode());
        e.setTargetClauseCode(target.clauseCode());
        e.setDocumentVersionId(documentVersionId);
        e.setAnalyzedAt(at);
        try {
            jpa.saveAndFlush(e);
        } catch (DataIntegrityViolationException alreadyRecorded) {
            // Une analyse simultanée l'a consignée la première : c'est le même fait.
        }
    }
}
