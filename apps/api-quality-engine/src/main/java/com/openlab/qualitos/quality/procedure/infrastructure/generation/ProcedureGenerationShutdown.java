package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.procedure.application.GenerationExecutor;
import com.openlab.qualitos.quality.procedure.application.ProcedureService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * L'arrêt du moteur (redéploiement, redémarrage) : les générations que cette
 * instance menait passent en ECHEC tout de suite, au lieu de rester en cours jusqu'à
 * leur échéance. Un arrêt brutal, qui ne passe pas ici, est rattrapé par l'échéance.
 */
@Component
public class ProcedureGenerationShutdown {

    private static final Logger log = LoggerFactory.getLogger(ProcedureGenerationShutdown.class);

    private final GenerationExecutor executor;
    private final ProcedureService service;

    public ProcedureGenerationShutdown(GenerationExecutor executor, ProcedureService service) {
        this.executor = executor;
        this.service = service;
    }

    @PreDestroy
    void interruptRunning() {
        for (Map.Entry<UUID, UUID> job : executor.inFlight().entrySet()) {
            try {
                TenantContext.setTenantId(job.getValue().toString());
                service.interrupt(job.getValue(), job.getKey());
            } catch (RuntimeException e) {
                log.warn("Génération non marquée interrompue à l'arrêt ({})", e.getClass().getSimpleName());
            } finally {
                TenantContext.clear();
            }
        }
    }
}
