package com.openlab.qualitos.quality.storyboard.application;

import com.openlab.qualitos.quality.storyboard.domain.IndicatorDraft;
import com.openlab.qualitos.quality.storyboard.domain.InvalidKpiSelectionException;
import com.openlab.qualitos.quality.storyboard.domain.InvalidStoryboardMonthException;
import com.openlab.qualitos.quality.storyboard.domain.KpiReading;
import com.openlab.qualitos.quality.storyboard.domain.KpiReadings;
import com.openlab.qualitos.quality.storyboard.domain.StoryboardKpiInactiveException;
import com.openlab.qualitos.quality.storyboard.domain.StoryboardKpiNotFoundException;
import com.openlab.qualitos.quality.storyboard.domain.TrackedKpi;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StoryboardPrefillServiceTest {

    static final UUID TENANT = UUID.randomUUID();
    static final UUID OTHER_TENANT = UUID.randomUUID();
    static final UUID FPY = UUID.randomUUID();
    static final UUID CAPA = UUID.randomUUID();

    /** Un module KPI en mémoire, qui range chaque KPI et ses relevés sous son client. */
    static final class InMemoryKpis implements KpiReadings {
        final Map<UUID, UUID> owner = new HashMap<>();
        final Map<UUID, TrackedKpi> kpis = new HashMap<>();
        final Map<UUID, List<KpiReading>> readings = new HashMap<>();

        InMemoryKpis add(UUID tenant, TrackedKpi kpi, KpiReading... rs) {
            owner.put(kpi.id(), tenant);
            kpis.put(kpi.id(), kpi);
            readings.put(kpi.id(), new ArrayList<>(Arrays.asList(rs)));
            return this;
        }

        @Override
        public Optional<TrackedKpi> find(UUID tenantId, UUID kpiId) {
            return tenantId.equals(owner.get(kpiId)) ? Optional.of(kpis.get(kpiId)) : Optional.empty();
        }

        @Override
        public List<KpiReading> startingBetween(UUID tenantId, UUID kpiId, Instant from, Instant to) {
            if (!tenantId.equals(owner.get(kpiId))) return List.of();
            return readings.get(kpiId).stream()
                    .filter(r -> !r.periodStart().isBefore(from) && r.periodStart().isBefore(to))
                    .toList();
        }

        @Override
        public Optional<Instant> latestStartBefore(UUID tenantId, UUID kpiId, Instant before) {
            if (!tenantId.equals(owner.get(kpiId))) return Optional.empty();
            return readings.get(kpiId).stream().map(KpiReading::periodStart)
                    .filter(t -> t.isBefore(before)).max(Instant::compareTo);
        }
    }

    static TrackedKpi kpi(UUID id, String name, boolean active, String frequency) {
        return new TrackedKpi(id, name, "%", TrackedKpi.TargetDirection.HIGHER_IS_BETTER,
                new BigDecimal("98"), active, frequency);
    }

    static KpiReading reading(String day, String value) {
        return new KpiReading(Instant.parse(day + "T00:00:00Z"), new BigDecimal(value));
    }

    private StoryboardPrefillService service(InMemoryKpis kpis) {
        return new StoryboardPrefillService(kpis, () -> TENANT);
    }

    @Test
    void eachKpi_getsItsReadingOfTheMonth_inTheRequestedOrder_withoutDuplicates() {
        InMemoryKpis kpis = new InMemoryKpis()
                .add(TENANT, kpi(FPY, "First Pass Yield", true, "MONTHLY"),
                        reading("2026-04-01", "96.2"), reading("2026-05-01", "97.4"), reading("2026-06-01", "99"))
                .add(TENANT, kpi(CAPA, "Délai CAPA", true, "MONTHLY"), reading("2026-05-01", "26"));

        StoryboardPrefillService.Prefill p = service(kpis).prefill("05/2026", List.of(CAPA, FPY, CAPA));

        assertThat(p.period()).isEqualTo("05/2026");
        assertThat(p.points()).extracting(IndicatorDraft::kpiId).containsExactly(CAPA, FPY);
        assertThat(p.points().get(1).value()).isEqualTo("97,4");
        assertThat(p.points().get(1).trend()).isEqualTo("+1,2 pt");
        assertThat(p.points().get(0).trend()).isNull();
    }

    /** Le mois mesuré précédent n'est pas forcément le mois d'avant : un trou ne vaut pas zéro. */
    @Test
    void theTrend_comparesWithTheLastMeasuredMonth_acrossAGap() {
        InMemoryKpis kpis = new InMemoryKpis().add(TENANT, kpi(FPY, "FPY", true, "WEEKLY"),
                reading("2026-02-02", "90"), reading("2026-02-09", "92"),
                reading("2026-05-04", "95"), reading("2026-05-11", "96"));

        IndicatorDraft d = service(kpis).prefill("05/2026", List.of(FPY)).points().get(0);

        assertThat(d.value()).isEqualTo("95,5");
        assertThat(d.readings()).isEqualTo(2);
        assertThat(d.trend()).isEqualTo("+4,5 pt");
    }

    @Test
    void aKpiWithoutReadingThatMonth_isSaid_notFilled() {
        InMemoryKpis kpis = new InMemoryKpis().add(TENANT, kpi(FPY, "FPY", true, "QUARTERLY"),
                reading("2026-04-01", "96"));

        IndicatorDraft d = service(kpis).prefill("05/2026", List.of(FPY)).points().get(0);

        assertThat(d.availability()).isEqualTo(IndicatorDraft.Availability.NO_MEASUREMENT);
        assertThat(d.value()).isNull();
        assertThat(d.frequency()).isEqualTo("QUARTERLY");
    }

    @Test
    void aKpiOfAnotherTenant_doesNotExist() {
        InMemoryKpis kpis = new InMemoryKpis().add(OTHER_TENANT, kpi(FPY, "FPY", true, "MONTHLY"),
                reading("2026-05-01", "96"));

        assertThatThrownBy(() -> service(kpis).prefill("05/2026", List.of(FPY)))
                .isInstanceOf(StoryboardKpiNotFoundException.class);
    }

    @Test
    void anInactiveKpi_isRefused() {
        InMemoryKpis kpis = new InMemoryKpis().add(TENANT, kpi(FPY, "FPY", false, "MONTHLY"));

        assertThatThrownBy(() -> service(kpis).prefill("05/2026", List.of(FPY)))
                .isInstanceOf(StoryboardKpiInactiveException.class);
    }

    @Test
    void theSelection_isBounded() {
        StoryboardPrefillService s = service(new InMemoryKpis());
        List<UUID> tooMany = IntStream.range(0, StoryboardPrefillService.MAX_KPIS + 1)
                .mapToObj(i -> UUID.randomUUID()).toList();
        List<UUID> onlyNull = new ArrayList<>();
        onlyNull.add(null);

        assertThatThrownBy(() -> s.prefill("05/2026", List.of())).isInstanceOf(InvalidKpiSelectionException.class);
        assertThatThrownBy(() -> s.prefill("05/2026", null)).isInstanceOf(InvalidKpiSelectionException.class);
        assertThatThrownBy(() -> s.prefill("05/2026", onlyNull)).isInstanceOf(InvalidKpiSelectionException.class);
        assertThatThrownBy(() -> s.prefill("05/2026", tooMany)).isInstanceOf(InvalidKpiSelectionException.class);
    }

    @Test
    void thePeriod_mustBeAMonth() {
        assertThatThrownBy(() -> service(new InMemoryKpis()).prefill("Mai 2026", List.of(FPY)))
                .isInstanceOf(InvalidStoryboardMonthException.class);
    }
}
