package com.openlab.qualitos.quality.pdca.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Agrégat — un cycle PDCA et ses étapes.
 *
 * <p>Les règles de la roue sont ici, pas dans le service : avancer exige que les
 * étapes de la phase soient terminées, un cycle terminé ne s'annule pas, une
 * étape de la phase en cours ne se supprime pas. L'heure entre en paramètre.
 */
public final class PdcaCycle {

    private UUID id;
    private final UUID tenantId;
    private final String title;
    private final String description;
    private final UUID ownerId;
    private final Instant createdAt;
    private PdcaStatus status = PdcaStatus.PLAN;
    private Instant updatedAt;
    private Instant completedAt;
    private final List<PdcaStep> steps = new ArrayList<>();

    private PdcaCycle(UUID tenantId, String title, String description, UUID ownerId, Instant createdAt) {
        this.tenantId = tenantId;
        this.title = title;
        this.description = description;
        this.ownerId = ownerId;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public static PdcaCycle open(UUID tenantId, String title, String description, UUID ownerId, Instant now) {
        return new PdcaCycle(tenantId, title, description, ownerId, now);
    }

    /** Reconstruction depuis la persistance : aucune transition rejouée. */
    public static PdcaCycle rehydrate(UUID id, UUID tenantId, String title, String description,
                                      PdcaStatus status, UUID ownerId, Instant createdAt,
                                      Instant updatedAt, Instant completedAt, List<PdcaStep> steps) {
        PdcaCycle cycle = new PdcaCycle(tenantId, title, description, ownerId, createdAt);
        cycle.id = id;
        cycle.status = status;
        cycle.updatedAt = updatedAt;
        cycle.completedAt = completedAt;
        cycle.steps.addAll(steps);
        return cycle;
    }

    public void advance(Instant now) {
        PdcaPhase currentPhase = status.toPhase();
        if (currentPhase != null && !steps.stream()
                .filter(s -> s.getPhase() == currentPhase)
                .allMatch(s -> s.getStatus() == StepStatus.DONE)) {
            throw new PdcaStateException(
                    "All steps in phase " + currentPhase + " must be DONE before advancing");
        }
        this.status = status.next();
        if (status == PdcaStatus.COMPLETED) {
            this.completedAt = now;
        }
        this.updatedAt = now;
    }

    public void cancel(Instant now) {
        if (status == PdcaStatus.COMPLETED) {
            throw new PdcaStateException("Completed cycle cannot be cancelled");
        }
        if (status == PdcaStatus.CANCELLED) {
            throw new PdcaStateException("Cycle is already cancelled");
        }
        this.status = PdcaStatus.CANCELLED;
        this.updatedAt = now;
    }

    public PdcaStep addStep(PdcaStep.Draft draft, Instant now) {
        PdcaStep step = new PdcaStep(draft, now);
        steps.add(step);
        return step;
    }

    /** L'étape de CE cycle ; celle d'un autre cycle est introuvable, pas interdite (OWASP A01). */
    public PdcaStep requireStep(UUID stepId) {
        return steps.stream()
                .filter(s -> stepId.equals(s.getId()))
                .findFirst()
                .orElseThrow(() -> new PdcaStepNotFoundException(stepId));
    }

    /** Enregistre la saisie du panneau d'étape ; un cycle clos se relit, il ne se réécrit pas. */
    public PdcaStep editStep(UUID stepId, PdcaStep.Edit edit, Instant now) {
        PdcaStep step = requireStep(stepId);
        if (isClosed()) {
            throw new PdcaStateException("Cannot edit a step on a " + status + " cycle");
        }
        step.edit(edit, now);
        return step;
    }

    public void removeStep(UUID stepId) {
        PdcaStep step = requireStep(stepId);
        PdcaPhase currentPhase = status.toPhase();
        if (step.getPhase() == currentPhase) {
            throw new PdcaStateException(
                    "Cannot delete a step belonging to the active phase " + currentPhase);
        }
        steps.remove(step);
    }

    /**
     * Un cycle clos ou annulé ne se regarnit plus : une pièce ajoutée après coup
     * a pu être fabriquée après le constat.
     */
    public void requireOpenForEvidence() {
        if (isClosed()) {
            throw new PdcaStateException("Cannot change evidence on a " + status + " cycle");
        }
    }

    private boolean isClosed() {
        return status == PdcaStatus.COMPLETED || status == PdcaStatus.CANCELLED;
    }

    public void assignId(UUID id) { this.id = id; }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public PdcaStatus getStatus() { return status; }
    public UUID getOwnerId() { return ownerId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public List<PdcaStep> getSteps() { return List.copyOf(steps); }
}
