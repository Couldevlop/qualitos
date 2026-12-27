package com.openlab.qualitos.quality.pdca.infrastructure;

import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidence;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidenceRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class PdcaStepEvidenceRepositoryAdapter implements PdcaStepEvidenceRepository {

    private final PdcaStepEvidenceJpaRepository jpa;
    private final PdcaStepJpaRepository steps;

    public PdcaStepEvidenceRepositoryAdapter(PdcaStepEvidenceJpaRepository jpa, PdcaStepJpaRepository steps) {
        this.jpa = jpa;
        this.steps = steps;
    }

    @Override
    public List<PdcaStepEvidence> findForCycle(UUID tenantId, UUID cycleId) {
        return jpa.findForCycle(tenantId, cycleId).stream().map(PdcaMapper::toDomain).toList();
    }

    @Override
    public Optional<PdcaStepEvidence> findOnStep(UUID id, UUID tenantId, UUID stepId) {
        return jpa.findByIdAndTenantIdAndStepId(id, tenantId, stepId).map(PdcaMapper::toDomain);
    }

    @Override
    public void lockStep(UUID tenantId, UUID stepId) {
        steps.findForUpdate(stepId, tenantId);
    }

    @Override
    public long countOnStep(UUID tenantId, UUID stepId) {
        return jpa.countByTenantIdAndStepId(tenantId, stepId);
    }

    @Override
    public long sumSizeBytes(UUID tenantId, UUID cycleId) {
        return jpa.sumSizeBytes(tenantId, cycleId);
    }

    @Override
    public PdcaStepEvidence add(PdcaStepEvidence evidence) {
        return PdcaMapper.toDomain(jpa.save(PdcaMapper.toEntity(evidence)));
    }

    @Override
    public void delete(PdcaStepEvidence evidence) {
        jpa.findByIdAndTenantIdAndStepId(evidence.id(), evidence.tenantId(), evidence.stepId())
                .ifPresent(jpa::delete);
    }
}
