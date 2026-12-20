package com.openlab.qualitos.quality.storyboard.infrastructure;

import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.kpi.KpiDefinition;
import com.openlab.qualitos.quality.kpi.KpiDefinitionRepository;
import com.openlab.qualitos.quality.kpi.KpiDirection;
import com.openlab.qualitos.quality.kpi.KpiMeasurement;
import com.openlab.qualitos.quality.kpi.KpiMeasurementRepository;
import com.openlab.qualitos.quality.kpi.KpiStatus;
import com.openlab.qualitos.quality.storyboard.domain.TrackedKpi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class KpiReadingsAdapterTest {

    static final UUID TENANT = UUID.randomUUID();
    static final UUID KPI = UUID.randomUUID();

    final KpiDefinitionRepository definitions = mock(KpiDefinitionRepository.class);
    final KpiMeasurementRepository measurements = mock(KpiMeasurementRepository.class);
    final KpiReadingsAdapter adapter = new KpiReadingsAdapter(definitions, measurements);

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void aKpiOfAnotherTenant_isNotRead() {
        KpiDefinition d = new KpiDefinition();
        d.setId(KPI);
        d.setTenantId(UUID.randomUUID());
        when(definitions.findById(KPI)).thenReturn(Optional.of(d));

        assertThat(adapter.find(TENANT, KPI)).isEmpty();
    }

    @Test
    void theDirectionAndStatus_areTranslated_andMissingOnesStayMissing() {
        KpiDefinition d = new KpiDefinition();
        d.setId(KPI);
        d.setDirection(KpiDirection.HIGHER_IS_BETTER);
        d.setStatus(KpiStatus.ARCHIVED);

        TrackedKpi t = KpiReadingsAdapter.toTracked(d);
        assertThat(t.direction()).isEqualTo(TrackedKpi.TargetDirection.HIGHER_IS_BETTER);
        assertThat(t.active()).isFalse();
        assertThat(t.frequency()).isNull();

        d.setDirection(null);
        assertThat(KpiReadingsAdapter.toTracked(d).direction()).isNull();
    }

    @Test
    void readings_comeFromTheTenantScopedQueries() {
        Instant from = Instant.parse("2026-05-01T00:00:00Z");
        Instant to = Instant.parse("2026-06-01T00:00:00Z");
        KpiMeasurement m = new KpiMeasurement();
        m.setPeriodStart(from);
        m.setValue(BigDecimal.TEN);
        when(measurements.findStartingBetween(TENANT, KPI, from, to)).thenReturn(List.of(m));
        when(measurements.findFirstByTenantIdAndKpiIdAndPeriodStartLessThanOrderByPeriodStartDesc(TENANT, KPI, from))
                .thenReturn(Optional.of(m));

        assertThat(adapter.startingBetween(TENANT, KPI, from, to)).singleElement()
                .satisfies(r -> assertThat(r.value()).isEqualTo(BigDecimal.TEN));
        assertThat(adapter.latestStartBefore(TENANT, KPI, from)).contains(from);
    }

    @Test
    void theTenant_comesFromTheContext_andItsAbsenceIsRefused() {
        StoryboardTenantContextProvider provider = new StoryboardTenantContextProvider();
        assertThatThrownBy(provider::requireTenantId).isInstanceOf(MissingTenantContextException.class);

        TenantContext.setTenantId(TENANT.toString());
        assertThat(provider.requireTenantId()).isEqualTo(TENANT);
    }
}
