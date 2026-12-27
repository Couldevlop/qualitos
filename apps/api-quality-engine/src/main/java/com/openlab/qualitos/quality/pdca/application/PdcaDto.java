package com.openlab.qualitos.quality.pdca.application;

import com.openlab.qualitos.quality.pdca.domain.ActDecision;
import com.openlab.qualitos.quality.pdca.domain.MeasureResult;
import com.openlab.qualitos.quality.pdca.domain.PdcaPhase;
import com.openlab.qualitos.quality.pdca.domain.PdcaStatus;
import com.openlab.qualitos.quality.pdca.domain.StepContent;
import com.openlab.qualitos.quality.pdca.domain.StepStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class PdcaDto {

    private PdcaDto() {}

    public record CreateCycleRequest(String title, String description, UUID ownerId) {}

    public record StepRequest(
            String title,
            String description,
            PdcaPhase phase,
            StepStatus status,
            UUID assigneeId,
            LocalDate dueDate
    ) {}

    /** La saisie complète du panneau d'étape : un champ nul est effacé. */
    public record StepEdit(PdcaPhase phase, StepStatus status, UUID assigneeId, LocalDate dueDate,
                           StepContent content) {}

    public record CycleResponse(
            UUID id,
            UUID tenantId,
            String title,
            String description,
            PdcaStatus status,
            UUID ownerId,
            Instant createdAt,
            Instant updatedAt,
            Instant completedAt,
            List<StepResponse> steps
    ) {}

    public record StepResponse(
            UUID id,
            UUID cycleId,
            PdcaPhase phase,
            String title,
            String description,
            StepStatus status,
            UUID assigneeId,
            LocalDate dueDate,
            String mainCause,
            String comments,
            String actionTaken,
            LocalDate implementedOn,
            BigDecimal baselineValue,
            BigDecimal targetValue,
            BigDecimal measuredValue,
            String measureUnit,
            ActDecision actDecision,
            String followUp,
            MeasureResult result,
            Instant createdAt,
            Instant updatedAt
    ) {}

    /** Une page de cycles, sans rien emprunter au cadre de persistance. */
    public record CyclePage(List<CycleResponse> content, long totalElements) {}
}
