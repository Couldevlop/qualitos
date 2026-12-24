package com.openlab.qualitos.quality.nonconformity.photoanalysis.infrastructure;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.nonconformity.photoanalysis.application.PhotoAnalysisPorts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Le fil de fond des analyses de photos : UN fil et une file de {@value #QUEUE}. Le
 * modèle local sert aussi les rédactions, plus longues : une photo à la fois lui suffit.
 *
 * <p>Le client et l'acteur de la demande sont posés pour la durée du travail, puis
 * retirés, même en cas d'échec : la portée du lecteur vaut aussi en arrière-plan.
 */
public class BackgroundPhotoAnalysisExecutor implements PhotoAnalysisPorts.Executor {

    static final int QUEUE = 8;
    /** Les places d'un client, en cours et en file confondues. */
    static final int TENANT_SLOTS = 3;

    private static final Logger log = LoggerFactory.getLogger(BackgroundPhotoAnalysisExecutor.class);

    private final ExecutorService executor;
    /** Analyse → client ; lu et modifié sous le verrou de l'instance. */
    private final Map<UUID, UUID> inFlight = new HashMap<>();

    public BackgroundPhotoAnalysisExecutor() {
        this(new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(QUEUE), r -> {
            Thread t = new Thread(r, "nc-photo-analysis");
            t.setDaemon(true);
            return t;
        }, new ThreadPoolExecutor.AbortPolicy()));
    }

    BackgroundPhotoAnalysisExecutor(ExecutorService executor) {
        this.executor = executor;
    }

    @Override
    public synchronized Admission submit(UUID tenantId, UUID analysisId, Runnable work) {
        if (inFlight.values().stream().filter(tenantId::equals).count() >= TENANT_SLOTS) {
            return Admission.TENANT_BUSY;
        }
        // Lu dans le fil de la demande, posé dans le fil de fond.
        SecurityContext security = SecurityContextHolder.createEmptyContext();
        security.setAuthentication(SecurityContextHolder.getContext().getAuthentication());
        inFlight.put(analysisId, tenantId);
        try {
            executor.execute(() -> run(tenantId, analysisId, security, work));
            return Admission.ACCEPTED;
        } catch (RejectedExecutionException e) {
            inFlight.remove(analysisId);
            return Admission.FULL;
        }
    }

    private void run(UUID tenantId, UUID analysisId, SecurityContext security, Runnable work) {
        try {
            TenantContext.setTenantId(tenantId.toString());
            SecurityContextHolder.setContext(security);
            work.run();
        } catch (RuntimeException e) {
            log.warn("Analyse de photo interrompue ({})", e.getClass().getSimpleName());
        } finally {
            SecurityContextHolder.clearContext();
            TenantContext.clear();
            release(analysisId);
        }
    }

    private synchronized void release(UUID analysisId) {
        inFlight.remove(analysisId);
    }

    /** L'arrêt : une orpheline expirera à son échéance. */
    public void shutdown() {
        executor.shutdownNow();
    }
}
