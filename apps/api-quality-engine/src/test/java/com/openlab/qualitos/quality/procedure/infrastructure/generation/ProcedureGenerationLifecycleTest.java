package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.procedure.application.GenerationExecutor;
import com.openlab.qualitos.quality.procedure.application.ProcedureService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** L'arrêt du moteur interrompt ses tâches ; le balayage passe les orphelines en échec. */
class ProcedureGenerationLifecycleTest {

    private static final UUID TENANT_A = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID TENANT_B = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Test
    void stopping_interrupts_each_running_job_under_its_tenant() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        Map<UUID, UUID> running = new LinkedHashMap<>();
        running.put(first, TENANT_A);
        running.put(second, TENANT_B);
        GenerationExecutor executor = mock(GenerationExecutor.class);
        when(executor.inFlight()).thenReturn(running);
        ProcedureService service = mock(ProcedureService.class);
        List<String> tenants = new ArrayList<>();
        doAnswer(i -> {
            tenants.add(TenantContext.getTenantId());
            if (i.getArgument(1).equals(first)) {
                throw new IllegalStateException("base fermée");
            }
            return null;
        }).when(service).interrupt(any(), any());

        new ProcedureGenerationShutdown(executor, service).interruptRunning();

        verify(service).interrupt(TENANT_A, first);
        verify(service).interrupt(TENANT_B, second);
        assertThat(tenants).containsExactly(TENANT_A.toString(), TENANT_B.toString());
        assertThat(TenantContext.hasTenant()).isFalse();
    }

    @Test
    void the_sweep_fails_the_overdue_jobs_and_survives_a_failure() {
        ProcedureService service = mock(ProcedureService.class);
        ProcedureGenerationSweeper sweeper = new ProcedureGenerationSweeper(service);

        when(service.failOverdueGenerations()).thenReturn(2);
        sweeper.run();
        when(service.failOverdueGenerations()).thenReturn(0);
        sweeper.run();
        when(service.failOverdueGenerations()).thenThrow(new IllegalStateException("base muette"));
        sweeper.run();

        verify(service, org.mockito.Mockito.times(3)).failOverdueGenerations();
    }
}
