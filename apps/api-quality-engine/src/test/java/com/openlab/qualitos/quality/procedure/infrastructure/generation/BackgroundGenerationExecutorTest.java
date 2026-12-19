package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.procedure.application.GenerationExecutor.Admission;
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
    private static final UUID OTHER_TENANT = UUID.fromString("33333333-3333-3333-3333-333333333333");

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
        })).isEqualTo(Admission.ACCEPTED);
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
        assertThat(executor.submit(TENANT, JOB, () -> { })).isEqualTo(Admission.FULL);
        assertThat(executor.inFlight()).isEmpty();
    }

    @Test
    void a_tenant_that_fills_its_places_does_not_hold_back_another_tenant() {
        for (int i = 0; i < BackgroundGenerationExecutor.TENANT_SLOTS; i++) {
            assertThat(executor.submit(TENANT, UUID.randomUUID(), () -> { })).isEqualTo(Admission.ACCEPTED);
        }
        assertThat(executor.submit(TENANT, UUID.randomUUID(), () -> { })).isEqualTo(Admission.TENANT_BUSY);
        assertThat(executor.submit(OTHER_TENANT, JOB, () -> { })).isEqualTo(Admission.ACCEPTED);
        assertThat(pool.held).hasSize(BackgroundGenerationExecutor.TENANT_SLOTS + 1);

        // Une tâche finie rend sa place à son client.
        pool.held.remove(0).run();
        assertThat(executor.submit(TENANT, UUID.randomUUID(), () -> { })).isEqualTo(Admission.ACCEPTED);
    }

    @Test
    void a_cancelled_job_gives_back_its_place_and_never_runs() {
        List<String> ran = new ArrayList<>();
        UUID second = UUID.randomUUID();
        executor.submit(TENANT, JOB, () -> ran.add("premier"));
        executor.submit(TENANT, second, () -> ran.add("second"));

        executor.cancel(JOB);
        executor.cancel(JOB);
        executor.cancel(UUID.randomUUID());

        assertThat(executor.inFlight()).containsOnlyKeys(second);
        assertThat(executor.submit(TENANT, UUID.randomUUID(), () -> { })).isEqualTo(Admission.ACCEPTED);
        pool.held.get(0).run();
        assertThat(ran).isEmpty();
        pool.held.get(1).run();
        assertThat(ran).containsExactly("second");
    }

    @Test
    void the_real_pool_drops_a_cancelled_job_from_its_queue() throws Exception {
        java.util.concurrent.ThreadPoolExecutor one = new java.util.concurrent.ThreadPoolExecutor(1, 1, 0,
                TimeUnit.MILLISECONDS, new java.util.concurrent.ArrayBlockingQueue<>(1));
        BackgroundGenerationExecutor real = new BackgroundGenerationExecutor(one);
        CountDownLatch busy = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try {
            real.submit(TENANT, JOB, () -> {
                busy.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            assertThat(busy.await(5, TimeUnit.SECONDS)).isTrue();
            UUID queued = UUID.randomUUID();
            assertThat(real.submit(OTHER_TENANT, queued, () -> { })).isEqualTo(Admission.ACCEPTED);
            assertThat(one.getQueue()).hasSize(1);

            real.cancel(queued);

            assertThat(one.getQueue()).isEmpty();
            assertThat(real.submit(OTHER_TENANT, UUID.randomUUID(), () -> { })).isEqualTo(Admission.ACCEPTED);
        } finally {
            release.countDown();
            real.shutdown();
        }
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
            })).isEqualTo(Admission.ACCEPTED);
            assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(thread).containsExactly("procedure-generation");
        } finally {
            real.shutdown();
        }
    }
}
