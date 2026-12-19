package com.openlab.qualitos.quality.procedure.infrastructure.generation;

import com.openlab.qualitos.quality.procedure.application.ProcedureService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Le balayage des générations orphelines : une tâche restée en cours au-delà de son
 * échéance (moteur arrêté brutalement pendant la rédaction) passe en ECHEC, même si
 * personne ne la relit. Sans client fixé, comme les autres travaux de fond : la
 * politique RLS ne contraint pas ce chemin, qui parcourt tous les clients.
 *
 * <p>Même forme que les autres tâches : mince, inactive en profil « test »,
 * {@code fixedDelay} pour qu'un passage lent ne chevauche pas le suivant. Plusieurs
 * instances peuvent balayer ensemble : l'instruction ne touche que des tâches échues.
 */
@Component
@Profile("!test")
public class ProcedureGenerationSweeper {

    private static final Logger log = LoggerFactory.getLogger(ProcedureGenerationSweeper.class);

    private final ProcedureService service;

    public ProcedureGenerationSweeper(ProcedureService service) {
        this.service = service;
    }

    @Scheduled(
            initialDelayString = "${qualitos.procedures.generation.sweep-initial-delay-ms:60000}",
            fixedDelayString = "${qualitos.procedures.generation.sweep-delay-ms:300000}")
    public void run() {
        try {
            int failed = service.failOverdueGenerations();
            if (failed > 0) {
                log.info("[procedure-generation] {} génération(s) orpheline(s) passée(s) en échec", failed);
            }
        } catch (RuntimeException e) {
            // Une exception remontée à l'ordonnanceur arrêterait la tâche pour de bon.
            log.warn("[procedure-generation] balayage interrompu ({})", e.getClass().getSimpleName());
        }
    }
}
