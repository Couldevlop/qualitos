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

    /**
     * L'état saisi dans le panneau, en entier : un champ nul est effacé. La phase
     * n'est là que pour être vérifiée, elle ne se change pas.
     */
    public record Edit(PdcaPhase phase, StepStatus status, UUID assigneeId, LocalDate dueDate,
                       StepContent content) {}

    private UUID id;
    private final PdcaPhase phase;
    private String title;
    private String description;
    private StepStatus status;
    private UUID assigneeId;
    private LocalDate dueDate;
    private StepContent content = StepContent.EMPTY;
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
    public static PdcaStep rehydrate(UUID id, Draft state, StepContent content,
                                     Instant createdAt, Instant updatedAt) {
        PdcaStep step = new PdcaStep(state, createdAt);
        step.id = id;
        step.content = content;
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

    void edit(Edit edit, Instant now) {
        if (edit.phase() != null && edit.phase() != phase) {
            throw new PdcaStepContentException("The phase of a step cannot change: it is " + phase);
        }
        if (edit.status() == null) {
            throw new PdcaStepContentException("Step status is required");
        }
        edit.content().requireFits(phase);
        this.status = edit.status();
        this.assigneeId = edit.assigneeId();
        this.dueDate = edit.dueDate();
        this.content = edit.content();
        this.updatedAt = now;
    }

    /** Le verdict de la mesure ; nul hors CHECK, seule phase qui mesure. */
    public MeasureResult getResult() {
        return phase == PdcaPhase.CHECK ? content.result() : null;
    }

    public void assignId(UUID id) { this.id = id; }

    public UUID getId() { return id; }
    public PdcaPhase getPhase() { return phase; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public StepStatus getStatus() { return status; }
    public UUID getAssigneeId() { return assigneeId; }
    public LocalDate getDueDate() { return dueDate; }
    public StepContent getContent() { return content; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
