package com.openlab.qualitos.quality.storyboard.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class IndicatorDraftTest {

    static final UUID ID = UUID.randomUUID();

    static TrackedKpi kpi(String unit, TrackedKpi.TargetDirection direction, String target) {
        return new TrackedKpi(ID, "  First Pass Yield ", unit, direction,
                target == null ? null : new BigDecimal(target), true, "MONTHLY");
    }

    static KpiReading reading(String day, String value) {
        return new KpiReading(Instant.parse(day + "T00:00:00Z"), new BigDecimal(value));
    }

    @Test
    void aMonthlyKpi_takesItsReading_andComparesWithThePreviousOne() {
        IndicatorDraft d = IndicatorDraft.of(kpi("%", TrackedKpi.TargetDirection.HIGHER_IS_BETTER, "98.000000"),
                List.of(reading("2026-05-01", "97.400000")), List.of(reading("2026-04-01", "96.200000")));

        assertThat(d.kpiId()).isEqualTo(ID);
        assertThat(d.label()).isEqualTo("First Pass Yield");
        assertThat(d.unit()).isEqualTo("%");
        assertThat(d.value()).isEqualTo("97,4");
        assertThat(d.target()).isEqualTo("≥ 98");
        assertThat(d.trend()).isEqualTo("+1,2 pt");
        assertThat(d.availability()).isEqualTo(IndicatorDraft.Availability.MEASURED);
        assertThat(d.readings()).isEqualTo(1);
        assertThat(d.frequency()).isEqualTo("MONTHLY");
    }

    @Test
    void aLowerIsBetterKpi_getsAnUpperBoundTarget_andANegativeTrendInItsUnit() {
        IndicatorDraft down = IndicatorDraft.of(kpi("j", TrackedKpi.TargetDirection.LOWER_IS_BETTER, "30"),
                List.of(reading("2026-05-01", "26")), List.of(reading("2026-04-01", "29.5")));

        assertThat(down.target()).isEqualTo("≤ 30");
        assertThat(down.trend()).isEqualTo("-3,5 j");
    }

    @Test
    void anUnchangedValue_isStable_andAFirstReadingHasNoTrend() {
        IndicatorDraft same = IndicatorDraft.of(kpi(null, null, null),
                List.of(reading("2026-05-01", "26")), List.of(reading("2026-04-01", "26.000000")));
        IndicatorDraft first = IndicatorDraft.of(kpi(null, null, null),
                List.of(reading("2026-05-01", "26")), List.of());

        assertThat(same.trend()).isEqualTo("stable");
        assertThat(same.target()).isNull();
        assertThat(same.unit()).isNull();
        assertThat(first.trend()).isNull();
        assertThat(first.value()).isEqualTo("26");
    }

    @Test
    void aMonthWithoutReading_staysEmpty_nothingIsInvented() {
        IndicatorDraft d = IndicatorDraft.of(kpi("%", TrackedKpi.TargetDirection.HIGHER_IS_BETTER, "98"),
                List.of(), List.of(reading("2026-04-01", "96.2")));

        assertThat(d.availability()).isEqualTo(IndicatorDraft.Availability.NO_MEASUREMENT);
        assertThat(d.value()).isNull();
        assertThat(d.trend()).isNull();
        assertThat(d.readings()).isZero();
        assertThat(d.label()).isEqualTo("First Pass Yield");
        assertThat(d.target()).isEqualTo("≥ 98");
    }

    /** Un KPI hebdomadaire : quatre relevés en mai, leur moyenne ; avril aussi en moyenne. */
    @Test
    void severalReadingsInTheMonth_giveTheirAverage_onBothSidesOfTheTrend() {
        IndicatorDraft d = IndicatorDraft.of(kpi("%", TrackedKpi.TargetDirection.HIGHER_IS_BETTER, null),
                List.of(reading("2026-05-04", "96"), reading("2026-05-11", "97"),
                        reading("2026-05-18", "97"), reading("2026-05-25", "98")),
                List.of(reading("2026-04-06", "95"), reading("2026-04-13", "96")));

        assertThat(d.value()).isEqualTo("97");
        assertThat(d.readings()).isEqualTo(4);
        assertThat(d.trend()).isEqualTo("+1,5 pt");
    }

    @Test
    void anAverage_keepsTwoDecimals_orTheFinerPrecisionOfItsReadings() {
        assertThat(IndicatorDraft.format(IndicatorDraft.average(List.of(
                reading("2026-05-01", "1"), reading("2026-05-02", "2"), reading("2026-05-03", "2")))))
                .isEqualTo("1,67");
        assertThat(IndicatorDraft.format(IndicatorDraft.average(List.of(
                reading("2026-05-01", "0.0011"), reading("2026-05-02", "0.0012")))))
                .isEqualTo("0,0012");
    }

    @Test
    void format_dropsTrailingZeros_withoutScientificNotation() {
        assertThat(IndicatorDraft.format(new BigDecimal("1200.000000"))).isEqualTo("1200");
        assertThat(IndicatorDraft.format(new BigDecimal("1.2E+3"))).isEqualTo("1200");
        assertThat(IndicatorDraft.format(new BigDecimal("0.500000"))).isEqualTo("0,5");
    }

    @Test
    void aLongName_isCutToTheLineLimit() {
        TrackedKpi longName = new TrackedKpi(ID, "x".repeat(250), null, null, null, true, null);
        IndicatorDraft d = IndicatorDraft.of(longName, List.of(reading("2026-05-01", "1")), List.of());

        assertThat(d.label()).hasSize(IndicatorDraft.LABEL_MAX);
        assertThat(IndicatorDraft.of(new TrackedKpi(ID, null, " ", null, null, true, null),
                List.of(), List.of()).label()).isEmpty();
    }

    @Test
    void aTargetWithoutDirection_isNotGuessed() {
        assertThat(IndicatorDraft.target(new TrackedKpi(ID, "n", null, null, BigDecimal.ONE, true, null))).isNull();
    }
}
