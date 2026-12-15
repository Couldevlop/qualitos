package com.openlab.qualitos.iot.offboarding.application;

import com.openlab.qualitos.iot.offboarding.domain.PurgeResult;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.io.ByteArrayOutputStream;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IotOffboardingServiceTest {

    private static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private final IotTenantDataPort data = mock(IotTenantDataPort.class);
    private final IotOffboardingService service = new IotOffboardingService(data);

    @Test
    void export_writes_the_designated_tenant_into_the_given_stream() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        service.export(TENANT, out);

        verify(data).writeExport(TENANT, out);
    }

    @Test
    void purge_erases_then_refreshes_the_aggregate() {
        when(data.erase(TENANT)).thenReturn(Map.of("iot_telemetry", 4L));
        when(data.refreshAggregates()).thenReturn(true);

        PurgeResult result = service.purge(TENANT);

        assertThat(result.deletedRows()).containsEntry("iot_telemetry", 4L);
        assertThat(result.aggregateRefreshed()).isTrue();
        InOrder order = inOrder(data);
        order.verify(data).erase(TENANT);
        order.verify(data).refreshAggregates();
    }

    @Test
    void a_failed_erasure_does_not_refresh_and_propagates() {
        when(data.erase(TENANT)).thenThrow(new OffboardingFailedException("annulé", new RuntimeException()));

        assertThatThrownBy(() -> service.purge(TENANT)).isInstanceOf(OffboardingFailedException.class);
        verify(data, never()).refreshAggregates();
    }

    @Test
    void the_tenant_and_stream_are_required() {
        assertThatThrownBy(() -> service.purge(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.export(null, new ByteArrayOutputStream()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> service.export(TENANT, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new IotOffboardingService(null)).isInstanceOf(NullPointerException.class);
    }
}
