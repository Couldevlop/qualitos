package com.openlab.qualitos.quality.pdca.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Une étape d'un cycle, rangée sous une phase de la roue qui ne change plus. */
public final class PdcaStep {

    /** Ce qu'on fournit pour ouvrir une étape ; un statut absent vaut « en attente ». */
    public record Draft(PdcaPhase phase, String title, String description, StepStatus status,
                        UUID assigneeId, LocalDate dueDate) {}

    /** Modification partielle : un champ nul est laissé tel quel. */
    public record Patch(String title, String description, StepStatus status,
                        UUID assigneeId, LocalDate dueDate) {}

    private UUID id;
    private final PdcaPhase phase;
    private String title;
    private String description;
    private StepStatus status;
    private UUID assigneeId;
    private LocalDate dueDate;
    private final Instant createdAt;
    private Instant updatedAt;

    PdcaStep(Draft draft, Instant now) {
        this.phase = draft.phase();
        this.title = draft.title();
        this.description = draft.description();
        this.status = draft.status() != null ? draft.status() : StepStatus.PENDING;
        this.assigneeId = draft.assigneeId();
        this.dueDate = draft.dueDate();
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Reconstruction depuis la persistance : aucune règle rejouée. */
    public static PdcaStep rehydrate(UUID id, Draft state, Instant createdAt, Instant updatedAt) {
        PdcaStep step = new PdcaStep(state, createdAt);
        step.id = id;
        step.updatedAt = updatedAt;
        return step;
    }

    public void patch(Patch patch, Instant now) {
        if (patch.title() != null) {
            this.title = patch.title();
        }
        if (patch.description() != null) {
            this.description = patch.description();
        }
        if (patch.status() != null) {
            this.status = patch.status();
        }
        if (patch.assigneeId() != null) {
            this.assigneeId = patch.assigneeId();
        }
        if (patch.dueDate() != null) {
            this.dueDate = patch.dueDate();
        }
        this.updatedAt = now;
    }

    public void assignId(UUID id) { this.id = id; }

    public UUID getId() { return id; }
    public PdcaPhase getPhase() { return phase; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public StepStatus getStatus() { return status; }
    public UUID getAssigneeId() { return assigneeId; }
    public LocalDate getDueDate() { return dueDate; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
