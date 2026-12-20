package com.openlab.qualitos.quality.standards.suggestion.infrastructure;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.standards.suggestion.application.SuggestionPorts;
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
 * Le fil de fond des analyses de preuves : un pool borné de {@value #THREADS} fils et
 * une file de {@value #QUEUE} demandes. Au-delà, la demande est refusée : rien n'est
 * lancé, et l'analyse est rendue en échec avec sa raison.
 *
 * <p>Une analyse occupe son fil le temps d'une réponse du modèle — trois minutes pour un
 * long document sur un modèle local sans GPU. Un client n'occupe pas plus de
 * {@value #TENANT_SLOTS} places, en cours ou en file : il ne peut pas saturer le fil des
 * autres.
 *
 * <p>Le fil de fond n'hérite d'aucun contexte : le client (isolement RLS, en-tête de la
 * passerelle IA) et le contexte de sécurité de la demande (l'acteur) sont posés pour la
 * durée du travail, puis retirés, même en cas d'échec.
 */
public class BackgroundAnalysisExecutor implements SuggestionPorts.AnalysisExecutor {

    static final int THREADS = 2;
    static final int QUEUE = 8;
    /** Les places d'un client, en cours et en file confondues. */
    static final int TENANT_SLOTS = 2;

    private static final Logger log = LoggerFactory.getLogger(BackgroundAnalysisExecutor.class);

    private final ExecutorService executor;
    /** Analyse → client ; lu et modifié sous le verrou de l'instance. */
    private final Map<UUID, UUID> inFlight = new HashMap<>();

    public BackgroundAnalysisExecutor() {
        this(new ThreadPoolExecutor(THREADS, THREADS, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(QUEUE),
                r -> {
                    Thread t = new Thread(r, "evidence-analysis");
                    t.setDaemon(true);
                    return t;
                }, new ThreadPoolExecutor.AbortPolicy()));
    }

    BackgroundAnalysisExecutor(ExecutorService executor) {
        this.executor = executor;
    }

    @Override
    public synchronized Admission submit(UUID tenantId, UUID analysisId, Runnable work) {
        long taken = inFlight.values().stream().filter(tenantId::equals).count();
        if (taken >= TENANT_SLOTS) {
            log.warn("Analyse de preuve refusée : places du client occupées");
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
            log.warn("Analyse de preuve refusée : file pleine");
            return Admission.FULL;
        }
    }

    void run(UUID tenantId, UUID analysisId, SecurityContext security, Runnable work) {
        try {
            TenantContext.setTenantId(tenantId.toString());
            SecurityContextHolder.setContext(security);
            work.run();
        } catch (RuntimeException e) {
            log.warn("Analyse de preuve interrompue ({})", e.getClass().getSimpleName());
        } finally {
            SecurityContextHolder.clearContext();
            TenantContext.clear();
            release(analysisId);
        }
    }

    private synchronized void release(UUID analysisId) {
        inFlight.remove(analysisId);
    }

    /** Le nombre d'analyses acceptées par cette instance et pas encore terminées. */
    synchronized int inFlightCount() {
        return inFlight.size();
    }

    /** L'arrêt : plus aucune analyse n'est prise ; une orpheline expirera à son échéance. */
    public void shutdown() {
        executor.shutdownNow();
    }
}
