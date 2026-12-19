package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.procedure.application.GenerationExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Le fil de fond des générations par l'IA, sur le modèle de l'alimentation du corpus
 * RAG ({@code GedRagFeeder}) : un pool borné de {@value #THREADS} fils et une file de
 * {@value #QUEUE} demandes. Au-delà, la demande est refusée : rien n'est lancé.
 *
 * <p>Plusieurs fils, pas un seul : une rédaction occupe son fil le temps d'une réponse
 * de modèle (plus d'une minute sans GPU), et un fil unique ferait attendre chaque
 * client derrière tous les autres.
 *
 * <p>Le fil de fond n'hérite d'aucun contexte : le client (isolement RLS, en-tête de
 * la passerelle IA) et le contexte de sécurité de la demande (l'acteur) sont posés
 * pour la durée du travail, puis retirés, même en cas d'échec.
 */
public class BackgroundGenerationExecutor implements GenerationExecutor {

    static final int THREADS = 4;
    static final int QUEUE = 16;

    private static final Logger log = LoggerFactory.getLogger(BackgroundGenerationExecutor.class);

    private final ExecutorService executor;
    /** Tâche → client. */
    private final Map<UUID, UUID> inFlight = new ConcurrentHashMap<>();

    public BackgroundGenerationExecutor() {
        this(new ThreadPoolExecutor(THREADS, THREADS, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(QUEUE),
                r -> {
                    Thread t = new Thread(r, "procedure-generation");
                    t.setDaemon(true);
                    return t;
                }, new ThreadPoolExecutor.AbortPolicy()));
    }

    BackgroundGenerationExecutor(ExecutorService executor) {
        this.executor = executor;
    }

    @Override
    public boolean submit(UUID tenantId, UUID jobId, Runnable work) {
        // Lu dans le fil de la demande, posé dans le fil de fond.
        SecurityContext security = SecurityContextHolder.createEmptyContext();
        security.setAuthentication(SecurityContextHolder.getContext().getAuthentication());
        inFlight.put(jobId, tenantId);
        try {
            executor.execute(() -> run(tenantId, jobId, security, work));
            return true;
        } catch (RejectedExecutionException e) {
            inFlight.remove(jobId);
            log.warn("Génération de procédure refusée : file pleine");
            return false;
        }
    }

    void run(UUID tenantId, UUID jobId, SecurityContext security, Runnable work) {
        try {
            TenantContext.setTenantId(tenantId.toString());
            SecurityContextHolder.setContext(security);
            work.run();
        } catch (RuntimeException e) {
            log.warn("Génération de procédure interrompue ({})", e.getClass().getSimpleName());
        } finally {
            SecurityContextHolder.clearContext();
            TenantContext.clear();
            inFlight.remove(jobId);
        }
    }

    @Override
    public Map<UUID, UUID> inFlight() {
        return Map.copyOf(inFlight);
    }

    /** L'arrêt : plus aucune tâche n'est prise ; celles en cours sont interrompues par l'appelant. */
    public void shutdown() {
        executor.shutdownNow();
    }
}
