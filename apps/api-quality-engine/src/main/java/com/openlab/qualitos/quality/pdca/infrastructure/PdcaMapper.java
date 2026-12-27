package com.openlab.qualitos.quality.pdca.infrastructure;

import com.openlab.qualitos.quality.pdca.domain.PdcaCycle;
import com.openlab.qualitos.quality.pdca.domain.PdcaStep;
import com.openlab.qualitos.quality.pdca.domain.PdcaStepEvidence;
import com.openlab.qualitos.quality.pdca.domain.StepContent;

/** Traduction explicite entre le domaine et la persistance. */
final class PdcaMapper {

    private PdcaMapper() {}

    static void copy(PdcaCycle from, PdcaCycleJpaEntity to) {
        to.setTenantId(from.getTenantId());
        to.setTitle(from.getTitle());
        to.setDescription(from.getDescription());
        to.setStatus(from.getStatus());
        to.setOwnerId(from.getOwnerId());
        to.setCreatedAt(from.getCreatedAt());
        to.setUpdatedAt(from.getUpdatedAt());
        to.setCompletedAt(from.getCompletedAt());
    }

    static PdcaCycle toDomain(PdcaCycleJpaEntity e) {
        return PdcaCycle.rehydrate(e.getId(), e.getTenantId(), e.getTitle(), e.getDescription(),
                e.getStatus(), e.getOwnerId(), e.getCreatedAt(), e.getUpdatedAt(), e.getCompletedAt(),
                e.getSteps().stream().map(PdcaMapper::toDomain).toList());
    }

    static void copy(PdcaStep from, PdcaStepJpaEntity to) {
        to.setPhase(from.getPhase());
        to.setTitle(from.getTitle());
        to.setDescription(from.getDescription());
        to.setStatus(from.getStatus());
        to.setAssigneeId(from.getAssigneeId());
        to.setDueDate(from.getDueDate());
        StepContent content = from.getContent();
        to.setMainCause(content.mainCause());
        to.setComments(content.comments());
        to.setActionTaken(content.actionTaken());
        to.setImplementedOn(content.implementedOn());
        to.setBaselineValue(content.baselineValue());
        to.setTargetValue(content.targetValue());
        to.setMeasuredValue(content.measuredValue());
        to.setMeasureUnit(content.measureUnit());
        to.setActDecision(content.actDecision());
        to.setFollowUp(content.followUp());
        to.setCreatedAt(from.getCreatedAt());
        to.setUpdatedAt(from.getUpdatedAt());
    }

    static PdcaStep toDomain(PdcaStepJpaEntity e) {
        return PdcaStep.rehydrate(e.getId(), new PdcaStep.Draft(e.getPhase(), e.getTitle(),
                e.getDescription(), e.getStatus(), e.getAssigneeId(), e.getDueDate()),
                new StepContent(e.getMainCause(), e.getComments(), e.getActionTaken(), e.getImplementedOn(),
                        e.getBaselineValue(), e.getTargetValue(), e.getMeasuredValue(), e.getMeasureUnit(),
                        e.getActDecision(), e.getFollowUp()),
                e.getCreatedAt(), e.getUpdatedAt());
    }

    static PdcaStepEvidenceJpaEntity toEntity(PdcaStepEvidence from) {
        PdcaStepEvidenceJpaEntity e = new PdcaStepEvidenceJpaEntity();
        e.setTenantId(from.tenantId());
        e.setCycleId(from.cycleId());
        e.setStepId(from.stepId());
        e.setObjectKey(from.objectKey());
        e.setContentType(from.contentType());
        e.setSizeBytes(from.sizeBytes());
        e.setOriginalFilename(from.originalFilename());
        e.setUploadedBy(from.uploadedBy());
        e.setCreatedAt(from.createdAt());
        return e;
    }

    static PdcaStepEvidence toDomain(PdcaStepEvidenceJpaEntity e) {
        return new PdcaStepEvidence(e.getId(), e.getTenantId(), e.getCycleId(), e.getStepId(),
                e.getObjectKey(), e.getContentType(), e.getSizeBytes(), e.getOriginalFilename(),
                e.getUploadedBy(), e.getCreatedAt());
    }
}
