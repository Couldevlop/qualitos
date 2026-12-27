package com.openlab.qualitos.quality.pdca.web;

import com.openlab.qualitos.quality.pdca.application.PdcaDto;
import com.openlab.qualitos.quality.pdca.domain.PdcaPhase;
import com.openlab.qualitos.quality.pdca.domain.StepStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.UUID;

/** Corps de requête du module PDCA : la validation de forme s'arrête ici. */
public final class PdcaWebDto {

    private PdcaWebDto() {}

    public record CreateCycleRequest(
            @NotBlank(message = "Title is required") String title,
            String description,
            @NotNull(message = "Owner ID is required") UUID ownerId
    ) {
        PdcaDto.CreateCycleRequest toCommand() {
            return new PdcaDto.CreateCycleRequest(title, description, ownerId);
        }
    }

    public record StepRequest(
            @NotBlank(message = "Title is required") String title,
            String description,
            @NotNull(message = "Phase is required") PdcaPhase phase,
            StepStatus status,
            UUID assigneeId,
            LocalDate dueDate
    ) {
        PdcaDto.StepRequest toCommand() {
            return new PdcaDto.StepRequest(title, description, phase, status, assigneeId, dueDate);
        }
    }
}
