package com.openlab.qualitos.quality.pdca.application;

import com.openlab.qualitos.quality.pdca.domain.PdcaCycle;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleNotFoundException;
import com.openlab.qualitos.quality.pdca.domain.PdcaCycleRepository;
import com.openlab.qualitos.quality.pdca.domain.PdcaStatus;
import com.openlab.qualitos.quality.pdca.domain.PdcaStep;
import com.openlab.qualitos.quality.pdca.domain.StepContent;

import java.time.Clock;
import java.util.UUID;

/**
 * Cas d'usage des cycles PDCA. Les règles sont sur {@link PdcaCycle} ; ce
 * service charge le cycle du client, lui passe la main et l'enregistre.
 * La transaction est ouverte par l'appelant (contrôleur, ou module qui convertit).
 */
public class PdcaService {

    private final PdcaCycleRepository cycles;
    private final TenantProvider tenants;
    private final Clock clock;

    public PdcaService(PdcaCycleRepository cycles, TenantProvider tenants, Clock clock) {
        this.cycles = cycles;
        this.tenants = tenants;
        this.clock = clock;
    }

    public PdcaDto.CyclePage findAll(PdcaStatus status, PdcaCycleRepository.CycleQuery query) {
        PdcaCycleRepository.CyclePage page = cycles.list(tenants.requireTenantId(), status, query);
        return new PdcaDto.CyclePage(
                page.content().stream().map(PdcaService::toCycleResponse).toList(),
                page.totalElements());
    }

    public PdcaDto.CycleResponse findById(UUID id) {
        return toCycleResponse(load(id));
    }

    public PdcaDto.CycleResponse createCycle(PdcaDto.CreateCycleRequest request) {
        PdcaCycle cycle = PdcaCycle.open(tenants.requireTenantId(), request.title(),
                request.description(), request.ownerId(), clock.instant());
        return toCycleResponse(cycles.save(cycle));
    }

    public PdcaDto.CycleResponse advanceCycle(UUID id) {
        PdcaCycle cycle = loadForUpdate(id);
        cycle.advance(clock.instant());
        return toCycleResponse(cycles.save(cycle));
    }

    public PdcaDto.CycleResponse cancelCycle(UUID id) {
        PdcaCycle cycle = loadForUpdate(id);
        cycle.cancel(clock.instant());
        return toCycleResponse(cycles.save(cycle));
    }

    public PdcaDto.StepResponse addStep(UUID cycleId, PdcaDto.StepRequest request) {
        PdcaCycle cycle = loadForUpdate(cycleId);
        PdcaStep step = cycle.addStep(new PdcaStep.Draft(request.phase(), request.title(),
                request.description(), request.status(), request.assigneeId(), request.dueDate()),
                clock.instant());
        cycles.save(cycle);
        return toStepResponse(cycleId, step);
    }

    public PdcaDto.StepResponse updateStep(UUID cycleId, UUID stepId, PdcaDto.StepRequest request) {
        PdcaCycle cycle = loadForUpdate(cycleId);
        PdcaStep step = cycle.requireStep(stepId);
        step.patch(new PdcaStep.Patch(request.title(), request.description(), request.status(),
                request.assigneeId(), request.dueDate()), clock.instant());
        cycles.save(cycle);
        return toStepResponse(cycleId, step);
    }

    public PdcaDto.StepResponse editStep(UUID cycleId, UUID stepId, PdcaDto.StepEdit edit) {
        PdcaCycle cycle = loadForUpdate(cycleId);
        PdcaStep step = cycle.editStep(stepId, new PdcaStep.Edit(edit.phase(), edit.status(),
                edit.assigneeId(), edit.dueDate(), edit.content()), clock.instant());
        cycles.save(cycle);
        return toStepResponse(cycleId, step);
    }

    public void deleteStep(UUID cycleId, UUID stepId) {
        PdcaCycle cycle = loadForUpdate(cycleId);
        cycle.removeStep(stepId);
        cycles.save(cycle);
    }

    private PdcaCycle load(UUID id) {
        return cycles.findByIdAndTenantId(id, tenants.requireTenantId())
                .orElseThrow(() -> new PdcaCycleNotFoundException(id));
    }

    private PdcaCycle loadForUpdate(UUID id) {
        return cycles.findForUpdate(id, tenants.requireTenantId())
                .orElseThrow(() -> new PdcaCycleNotFoundException(id));
    }

    private static PdcaDto.CycleResponse toCycleResponse(PdcaCycle cycle) {
        return new PdcaDto.CycleResponse(
                cycle.getId(),
                cycle.getTenantId(),
                cycle.getTitle(),
                cycle.getDescription(),
                cycle.getStatus(),
                cycle.getOwnerId(),
                cycle.getCreatedAt(),
                cycle.getUpdatedAt(),
                cycle.getCompletedAt(),
                cycle.getSteps().stream().map(s -> toStepResponse(cycle.getId(), s)).toList());
    }

    private static PdcaDto.StepResponse toStepResponse(UUID cycleId, PdcaStep step) {
        StepContent content = step.getContent();
        return new PdcaDto.StepResponse(
                step.getId(),
                cycleId,
                step.getPhase(),
                step.getTitle(),
                step.getDescription(),
                step.getStatus(),
                step.getAssigneeId(),
                step.getDueDate(),
                content.mainCause(),
                content.comments(),
                content.actionTaken(),
                content.implementedOn(),
                content.baselineValue(),
                content.targetValue(),
                content.measuredValue(),
                content.measureUnit(),
                content.actDecision(),
                content.followUp(),
                step.getResult(),
                step.getCreatedAt(),
                step.getUpdatedAt());
    }
}
