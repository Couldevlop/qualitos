package com.openlab.qualitos.quality.standards.suggestion.web;

import com.openlab.qualitos.quality.standards.suggestion.domain.RefusalReason;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Les corps de requête de l'API ; le client et l'acteur n'y figurent jamais. */
public final class EvidenceSuggestionWebDto {

    private EvidenceSuggestionWebDto() {
    }

    public record AnalyzeBody(@NotNull UUID adoptionId, @NotNull UUID evidenceId) {
    }

    public record ProposalBody(@NotNull UUID adoptionId, @NotNull UUID documentId) {
    }

    public record RefuseBody(@NotNull RefusalReason reason) {
    }
}
