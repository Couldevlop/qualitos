package com.openlab.qualitos.quality.storyboard.infrastructure;

import com.openlab.qualitos.quality.kpi.KpiDefinition;
import com.openlab.qualitos.quality.kpi.KpiDefinitionRepository;
import com.openlab.qualitos.quality.kpi.KpiDirection;
import com.openlab.qualitos.quality.kpi.KpiMeasurement;
import com.openlab.qualitos.quality.kpi.KpiMeasurementRepository;
import com.openlab.qualitos.quality.kpi.KpiStatus;
import com.openlab.qualitos.quality.storyboard.domain.KpiReading;
import com.openlab.qualitos.quality.storyboard.domain.KpiReadings;
import com.openlab.qualitos.quality.storyboard.domain.TrackedKpi;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Lit les KPI et leurs relevés pour le storyboard.
 *
 * <p>La lecture d'un KPI par identifiant ne filtre pas le client : le filtre est
 * fait ici, comme le fait {@code KpiService.loadForTenant}. Les relevés, eux, sont
 * lus par des requêtes qui portent le client.
 */
@Component
public class KpiReadingsAdapter implements KpiReadings {

    private final KpiDefinitionRepository definitions;
    private final KpiMeasurementRepository measurements;

    public KpiReadingsAdapter(KpiDefinitionRepository definitions, KpiMeasurementRepository measurements) {
        this.definitions = definitions;
        this.measurements = measurements;
    }

    @Override
    public Optional<TrackedKpi> find(UUID tenantId, UUID kpiId) {
        return definitions.findById(kpiId)
                .filter(d -> tenantId.equals(d.getTenantId()))
                .map(KpiReadingsAdapter::toTracked);
    }

    @Override
    public List<KpiReading> startingBetween(UUID tenantId, UUID kpiId, Instant from, Instant to) {
        return measurements.findStartingBetween(tenantId, kpiId, from, to).stream()
                .map(m -> new KpiReading(m.getPeriodStart(), m.getValue()))
                .toList();
    }

    @Override
    public Optional<Instant> latestStartBefore(UUID tenantId, UUID kpiId, Instant before) {
        return measurements
                .findFirstByTenantIdAndKpiIdAndPeriodStartLessThanOrderByPeriodStartDesc(tenantId, kpiId, before)
                .map(KpiMeasurement::getPeriodStart);
    }

    static TrackedKpi toTracked(KpiDefinition d) {
        TrackedKpi.TargetDirection direction = d.getDirection() == null ? null
                : d.getDirection() == KpiDirection.LOWER_IS_BETTER
                ? TrackedKpi.TargetDirection.LOWER_IS_BETTER
                : TrackedKpi.TargetDirection.HIGHER_IS_BETTER;
        return new TrackedKpi(d.getId(), d.getName(), d.getUnit(), direction, d.getTargetValue(),
                d.getStatus() == KpiStatus.ACTIVE,
                d.getFrequency() == null ? null : d.getFrequency().name());
    }
}
