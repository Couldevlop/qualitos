package com.openlab.qualitos.iot.offboarding.domain;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OffboardingDomainTest {

    @Test
    void purge_result_keeps_order_totals_and_is_read_only() {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("iot_telemetry", 7L);
        counts.put("iot_devices", 2L);

        PurgeResult result = new PurgeResult(counts, true);
        counts.put("other", 1L);

        assertThat(result.deletedRows().keySet()).containsExactly("iot_telemetry", "iot_devices");
        assertThat(result.total()).isEqualTo(9L);
        assertThat(result.aggregateRefreshed()).isTrue();
        assertThatThrownBy(() -> result.deletedRows().put("x", 1L)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void purge_result_refuses_invalid_counts() {
        Map<String, Long> negative = Map.of("iot_devices", -1L);
        Map<String, Long> blank = Map.of(" ", 1L);
        Map<String, Long> nullCount = new HashMap<>();
        nullCount.put("iot_devices", null);

        assertThatThrownBy(() -> new PurgeResult(negative, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PurgeResult(blank, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PurgeResult(nullCount, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PurgeResult(null, false)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void export_entries_live_under_the_iot_hub_folder_and_cannot_escape_it() {
        assertThat(ExportLayout.entryFor("iot_devices")).isEqualTo("db/iot-hub/iot_devices.json");
        assertThatThrownBy(() -> ExportLayout.entryFor("../etc")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ExportLayout.entryFor(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
