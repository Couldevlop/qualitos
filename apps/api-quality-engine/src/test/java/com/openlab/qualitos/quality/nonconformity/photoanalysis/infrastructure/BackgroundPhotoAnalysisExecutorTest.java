package com.openlab.qualitos.quality.nonconformity.photoanalysis.infrastructure;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts.Executor.Admission;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Le fil de fond des photos : contexte posé puis retiré, file bornée, places par client. */
class BackgroundPhotoAnalysisExecutorTest {

    static final UUID TENANT = UUID.fromString("11111111-1111-1111-1111-111111111111");
    static final UUID OTHER_TENANT = UUID.fromString("33333333-3333-3333-3333-333333333333");

    /** Un exécuteur qui garde les tâches pour les lancer quand le test le décide, ou qui refuse tout. */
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

        @Override public void shutdown() { shutdown = true; }
        @Override public List<Runnable> shutdownNow() { shutdown = true; return List.copyOf(held); }
        @Override public boolean isShutdown() { return shutdown; }
        @Override public boolean isTerminated() { return shutdown; }
        @Override public boolean awaitTermination(long timeout, TimeUnit unit) { return true; }
    }

    final HeldExecutor pool = new HeldExecutor();
    final BackgroundPhotoAnalysisExecutor executor = new BackgroundPhotoAnalysisExecutor(pool);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    void le_travail_tourne_avec_le_client_et_l_acteur_de_la_demande_puis_les_perd() {
        Authentication who = new TestingAuthenticationToken("acteur", "x");
        SecurityContextHolder.getContext().setAuthentication(who);
        List<Object> seen = new ArrayList<>();

        assertThat(executor.submit(TENANT, UUID.randomUUID(), () -> {
            seen.add(TenantContext.getTenantId());
            seen.add(SecurityContextHolder.getContext().getAuthentication());
        })).isEqualTo(Admission.ACCEPTED);

        // La demande se termine : son fil perd son contexte avant que le travail ne commence.
        SecurityContextHolder.clearContext();
        pool.held.remove(0).run();

        assertThat(seen).containsExactly(TENANT.toString(), who);
        assertThat(TenantContext.hasTenant()).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void un_travail_en_echec_retire_quand_meme_son_contexte_et_sa_place() {
        for (int i = 0; i < BackgroundPhotoAnalysisExecutor.TENANT_SLOTS; i++) {
            executor.submit(TENANT, UUID.randomUUID(), () -> {
                throw new IllegalStateException("panne");
            });
        }
        pool.held.remove(0).run();
        assertThat(TenantContext.hasTenant()).isFalse();
        assertThat(executor.submit(TENANT, UUID.randomUUID(), () -> { })).isEqualTo(Admission.ACCEPTED);
    }

    @Test
    void une_file_pleine_ne_lance_rien() {
        pool.full = true;
        for (int i = 0; i <= BackgroundPhotoAnalysisExecutor.TENANT_SLOTS; i++) {
            assertThat(executor.submit(TENANT, UUID.randomUUID(), () -> { })).isEqualTo(Admission.FULL);
        }
    }

    @Test
    void un_client_qui_occupe_ses_places_ne_retient_pas_les_autres() {
        for (int i = 0; i < BackgroundPhotoAnalysisExecutor.TENANT_SLOTS; i++) {
            assertThat(executor.submit(TENANT, UUID.randomUUID(), () -> { })).isEqualTo(Admission.ACCEPTED);
        }
        assertThat(executor.submit(TENANT, UUID.randomUUID(), () -> { })).isEqualTo(Admission.TENANT_BUSY);
        assertThat(executor.submit(OTHER_TENANT, UUID.randomUUID(), () -> { })).isEqualTo(Admission.ACCEPTED);

        // Une analyse finie rend sa place à son client.
        pool.held.remove(0).run();
        assertThat(executor.submit(TENANT, UUID.randomUUID(), () -> { })).isEqualTo(Admission.ACCEPTED);
    }

    @Test
    void l_arret_coupe_le_pool() {
        executor.shutdown();
        assertThat(pool.shutdown).isTrue();
    }

    @Test
    void le_vrai_pool_tourne_sur_un_fil_de_fond() throws Exception {
        BackgroundPhotoAnalysisExecutor real = new BackgroundPhotoAnalysisExecutor();
        CountDownLatch done = new CountDownLatch(1);
        List<String> thread = new ArrayList<>();
        try {
            assertThat(real.submit(TENANT, UUID.randomUUID(), () -> {
                thread.add(Thread.currentThread().getName());
                done.countDown();
            })).isEqualTo(Admission.ACCEPTED);
            assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(thread).containsExactly("nc-photo-analysis");
        } finally {
            real.shutdown();
        }
    }
}
