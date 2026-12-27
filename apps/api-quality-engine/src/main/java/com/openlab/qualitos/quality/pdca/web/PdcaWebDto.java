package com.openlab.qualitos.quality.pdca.web;

import com.openlab.qualitos.quality.pdca.application.PdcaDto;
import com.openlab.qualitos.quality.pdca.domain.ActDecision;
import com.openlab.qualitos.quality.pdca.domain.PdcaPhase;
import com.openlab.qualitos.quality.pdca.domain.StepContent;
import com.openlab.qualitos.quality.pdca.domain.StepStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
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

    /**
     * L'état complet du panneau d'étape : un champ absent ou nul est effacé. Le
     * titre et la description n'y sont pas saisis, ils restent tels quels.
     */
    public record StepEditRequest(
            PdcaPhase phase,
            @NotNull(message = "Status is required") StepStatus status,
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
            String followUp
    ) {
        PdcaDto.StepEdit toCommand() {
            return new PdcaDto.StepEdit(phase, status, assigneeId, dueDate, new StepContent(
                    mainCause, comments, actionTaken, implementedOn, baselineValue, targetValue,
                    measuredValue, measureUnit, actDecision, followUp));
        }
    }
}
