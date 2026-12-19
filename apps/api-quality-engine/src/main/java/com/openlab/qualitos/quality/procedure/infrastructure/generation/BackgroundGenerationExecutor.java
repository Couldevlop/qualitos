package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.procedure.application.GenerationExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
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
 * client derrière tous les autres. Un client n'occupe pas plus de
 * {@value #TENANT_SLOTS} places, en cours ou en file : il ne peut pas saturer le fil
 * des autres.
 *
 * <p>Une tâche abandonnée (échue, interrompue) est annulée : retirée de la file si
 * elle y attend, son fil interrompu si elle tourne, et sa place rendue tout de suite.
 *
 * <p>Le fil de fond n'hérite d'aucun contexte : le client (isolement RLS, en-tête de
 * la passerelle IA) et le contexte de sécurité de la demande (l'acteur) sont posés
 * pour la durée du travail, puis retirés, même en cas d'échec.
 */
public class BackgroundGenerationExecutor implements GenerationExecutor {

    static final int THREADS = 4;
    static final int QUEUE = 16;
    /** Les places d'un client, en cours et en file confondues. */
    static final int TENANT_SLOTS = 2;

    private static final Logger log = LoggerFactory.getLogger(BackgroundGenerationExecutor.class);

    /** Une tâche acceptée : son client et le travail qu'on peut annuler. */
    private record Slot(UUID tenantId, FutureTask<Void> task) {
    }

    private final ExecutorService executor;
    /** Tâche → place ; lu et modifié sous le verrou de l'instance. */
    private final Map<UUID, Slot> inFlight = new HashMap<>();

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
    public synchronized Admission submit(UUID tenantId, UUID jobId, Runnable work) {
        long taken = inFlight.values().stream().filter(s -> s.tenantId().equals(tenantId)).count();
        if (taken >= TENANT_SLOTS) {
            log.warn("Génération de procédure refusée : places du client occupées");
            return Admission.TENANT_BUSY;
        }
        // Lu dans le fil de la demande, posé dans le fil de fond.
        SecurityContext security = SecurityContextHolder.createEmptyContext();
        security.setAuthentication(SecurityContextHolder.getContext().getAuthentication());
        FutureTask<Void> task = new FutureTask<>(() -> run(tenantId, jobId, security, work), null);
        inFlight.put(jobId, new Slot(tenantId, task));
        try {
            executor.execute(task);
            return Admission.ACCEPTED;
        } catch (RejectedExecutionException e) {
            inFlight.remove(jobId);
            log.warn("Génération de procédure refusée : file pleine");
            return Admission.FULL;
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
            release(jobId);
        }
    }

    private synchronized void release(UUID jobId) {
        inFlight.remove(jobId);
    }

    @Override
    public void cancel(UUID jobId) {
        Slot slot;
        synchronized (this) {
            slot = inFlight.remove(jobId);
        }
        if (slot == null) {
            return;
        }
        slot.task().cancel(true);
        if (executor instanceof ThreadPoolExecutor pool) {
            // Une tâche annulée en file y resterait jusqu'à son tour : elle en sort.
            pool.purge();
        }
    }

    @Override
    public synchronized Map<UUID, UUID> inFlight() {
        Map<UUID, UUID> copy = new HashMap<>();
        inFlight.forEach((job, slot) -> copy.put(job, slot.tenantId()));
        return Map.copyOf(copy);
    }

    /** L'arrêt : plus aucune tâche n'est prise ; celles en cours sont interrompues par l'appelant. */
    public void shutdown() {
        executor.shutdownNow();
    }
}
