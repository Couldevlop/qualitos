package com.openlab.qualitos.quality.pdca.application;

import com.openlab.qualitos.quality.pdca.domain.PdcaPhase;
import com.openlab.qualitos.quality.pdca.domain.PdcaStatus;
import com.openlab.qualitos.quality.pdca.domain.StepStatus;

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
            Instant createdAt,
            Instant updatedAt
    ) {}

    /** Une page de cycles, sans rien emprunter au cadre de persistance. */
    public record CyclePage(List<CycleResponse> content, long totalElements) {}
}
