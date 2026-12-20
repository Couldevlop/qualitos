package com.openlab.qualitos.quality.storyboard.application;

import com.openlab.qualitos.quality.storyboard.domain.IndicatorDraft;
import com.openlab.qualitos.quality.storyboard.domain.InvalidKpiSelectionException;
import com.openlab.qualitos.quality.storyboard.domain.KpiReading;
import com.openlab.qualitos.quality.storyboard.domain.KpiReadings;
import com.openlab.qualitos.quality.storyboard.domain.StoryboardKpiInactiveException;
import com.openlab.qualitos.quality.storyboard.domain.StoryboardKpiNotFoundException;
import com.openlab.qualitos.quality.storyboard.domain.StoryboardMonth;
import com.openlab.qualitos.quality.storyboard.domain.TrackedKpi;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Préremplit les lignes d'un storyboard depuis les KPI du client, pour un mois.
 *
 * <p>Rien n'est généré ici : on lit des relevés et on les met en forme. Les lignes
 * rendues restent modifiables à l'écran, et c'est l'utilisateur qui lance ensuite
 * la rédaction du récit.
 */
public class StoryboardPrefillService {

    /** Autant de KPI qu'un storyboard accepte de lignes. */
    public static final int MAX_KPIS = 50;

    private final KpiReadings kpis;
    private final TenantProvider tenants;

    public StoryboardPrefillService(KpiReadings kpis, TenantProvider tenants) {
        this.kpis = kpis;
        this.tenants = tenants;
    }

    public record Prefill(String period, List<IndicatorDraft> points) {}

    /**
     * Une ligne par KPI, dans l'ordre demandé, doublons retirés. Un KPI inconnu ou
     * d'un autre client fait échouer la demande entière (404), un KPI non actif
     * aussi (409) : on ne rend pas un storyboard à moitié faux sans le dire.
     */
    public Prefill prefill(String period, List<UUID> kpiIds) {
        StoryboardMonth month = StoryboardMonth.parse(period);
        LinkedHashSet<UUID> ids = new LinkedHashSet<>(kpiIds == null ? List.of() : kpiIds);
        ids.remove(null);
        if (ids.isEmpty() || ids.size() > MAX_KPIS) {
            throw new InvalidKpiSelectionException(MAX_KPIS);
        }
        UUID tenant = tenants.requireTenantId();
        List<IndicatorDraft> points = new ArrayList<>(ids.size());
        for (UUID id : ids) {
            TrackedKpi kpi = kpis.find(tenant, id).orElseThrow(() -> new StoryboardKpiNotFoundException(id));
            if (!kpi.active()) {
                throw new StoryboardKpiInactiveException(id);
            }
            List<KpiReading> inMonth = kpis.startingBetween(tenant, id, month.start(), month.end());
            points.add(IndicatorDraft.of(kpi, inMonth, previousMonth(tenant, id, month)));
        }
        return new Prefill(month.label(), List.copyOf(points));
    }

    /** Les relevés du dernier mois mesuré avant celui-ci, qui n'est pas forcément le mois d'avant. */
    private List<KpiReading> previousMonth(UUID tenant, UUID id, StoryboardMonth month) {
        Optional<Instant> latest = kpis.latestStartBefore(tenant, id, month.start());
        if (latest.isEmpty()) {
            return List.of();
        }
        StoryboardMonth previous = StoryboardMonth.containing(latest.get());
        return kpis.startingBetween(tenant, id, previous.start(), previous.end());
    }
}
