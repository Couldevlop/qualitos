package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.common.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Le fil de fond : le client et l'acteur posés pour la durée du travail, retirés après ; la file bornée. */
class BackgroundGenerationExecutorTest {

    private static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID JOB = UUID.fromString("22222222-2222-2222-2222-222222222222");

    /** Un exécuteur qui garde les tâches, pour les lancer quand le test le décide ; ou qui refuse tout. */
    static final class HeldExecutor extends AbstractExecutorService {
        final List<Runnable> held = new ArrayList<>();
        boolean full;
        boolean shutdown;

        @Override
        public void execute(Runnable command) {
            if (full) {
                throw new RejectedExecutionException("plein");
            }
            held.add(command);
        }

        @Override
        public void shutdown() {
            shutdown = true;
        }

        @Override
        public List<Runnable> shutdownNow() {
            shutdown = true;
            return List.copyOf(held);
        }

        @Override
        public boolean isShutdown() {
            return shutdown;
        }

        @Override
        public boolean isTerminated() {
            return shutdown;
        }

        @Override
        public boolean awaitTermination(long timeout, TimeUnit unit) {
            return true;
        }
    }

    private final HeldExecutor pool = new HeldExecutor();
    private final BackgroundGenerationExecutor executor = new BackgroundGenerationExecutor(pool);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    void the_work_runs_with_the_tenant_and_actor_of_the_request_then_both_are_removed() {
        Authentication who = new TestingAuthenticationToken("acteur", "x");
        SecurityContextHolder.getContext().setAuthentication(who);
        List<Object> seen = new ArrayList<>();

        assertThat(executor.submit(TENANT, JOB, () -> {
            seen.add(TenantContext.getTenantId());
            seen.add(SecurityContextHolder.getContext().getAuthentication());
        })).isTrue();
        assertThat(executor.inFlight()).isEqualTo(Map.of(JOB, TENANT));

        // La demande se termine : son fil perd son contexte avant que le travail ne commence.
        SecurityContextHolder.clearContext();
        pool.held.remove(0).run();

        assertThat(seen).containsExactly(TENANT.toString(), who);
        assertThat(TenantContext.hasTenant()).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(executor.inFlight()).isEmpty();
    }

    @Test
    void a_failing_work_still_removes_its_context() {
        executor.submit(TENANT, JOB, () -> {
            throw new IllegalStateException("panne");
        });
        pool.held.remove(0).run();
        assertThat(TenantContext.hasTenant()).isFalse();
        assertThat(executor.inFlight()).isEmpty();
    }

    @Test
    void a_full_queue_launches_nothing() {
        pool.full = true;
        assertThat(executor.submit(TENANT, JOB, () -> { })).isFalse();
        assertThat(executor.inFlight()).isEmpty();
    }

    @Test
    void shutting_down_stops_the_pool() {
        executor.shutdown();
        assertThat(pool.shutdown).isTrue();
    }

    @Test
    void the_real_pool_runs_the_work_on_a_background_thread() throws Exception {
        BackgroundGenerationExecutor real = new BackgroundGenerationExecutor();
        CountDownLatch done = new CountDownLatch(1);
        List<String> thread = new ArrayList<>();
        try {
            assertThat(real.submit(TENANT, JOB, () -> {
                thread.add(Thread.currentThread().getName());
                done.countDown();
            })).isTrue();
            assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(thread).containsExactly("procedure-generation");
        } finally {
            real.shutdown();
        }
    }
}
