package com.openlab.qualitos.quality.procedure.domain;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** La persistance des générations, déclarée par le domaine qui s'en sert. */
public interface GenerationJobRepository {

    /**
     * Enregistre la tâche. Une tâche neuve alors que le demandeur en a déjà une en
     * cours lève {@link GenerationAlreadyRunningException} ; une tâche changée
     * depuis sa lecture lève {@link ProcedureStateException}.
     */
    GenerationJob save(GenerationJob job);

    Optional<GenerationJob> findById(UUID tenantId, UUID id);

    /** La tâche en cours de ce demandeur, s'il en a une. */
    Optional<GenerationJob> findRunning(UUID tenantId, UUID requestedBy);

    /** Passe en échec (interrompue) toutes les tâches en cours dont l'échéance est passée ; rend leur nombre. */
    int failOverdue(Instant now);
}
