package com.openlab.qualitos.quality.storyboard.web;

import com.openlab.qualitos.quality.storyboard.application.StoryboardPrefillService;
import com.openlab.qualitos.quality.storyboard.domain.IndicatorDraft;
import com.openlab.qualitos.quality.storyboard.domain.StoryboardMonth;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** Ce que l'écran envoie et reçoit pour préremplir un storyboard. Aucun client dans le corps. */
public final class StoryboardPrefillWebDto {

    private StoryboardPrefillWebDto() {}

    public record PrefillRequest(
            @NotBlank @Pattern(regexp = StoryboardMonth.FORMAT) String period,
            @NotEmpty @Size(max = StoryboardPrefillService.MAX_KPIS) List<@NotNull UUID> kpiIds
    ) {}

    /**
     * Une ligne préremplie. {@code value} et {@code trend} sont vides quand
     * {@code availability} vaut {@code NO_MEASUREMENT} ; {@code readings} dit
     * combien de relevés font la valeur (plus d'un : c'est leur moyenne).
     */
    public record PrefillPoint(UUID kpiId, String label, String unit, String target, String value,
                               String trend, String availability, int readings, String frequency) {

        static PrefillPoint of(IndicatorDraft d) {
            return new PrefillPoint(d.kpiId(), d.label(), d.unit(), d.target(), d.value(), d.trend(),
                    d.availability().name(), d.readings(), d.frequency());
        }
    }

    public record PrefillResponse(String period, List<PrefillPoint> points) {

        static PrefillResponse of(StoryboardPrefillService.Prefill p) {
            return new PrefillResponse(p.period(), p.points().stream().map(PrefillPoint::of).toList());
        }
    }
}
