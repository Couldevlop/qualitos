package com.openlab.qualitos.quality.procedure.domain;

import java.util.UUID;

/** Tâche inconnue, d'un autre client ou d'un autre demandeur : les trois répondent de même (ADR 0081). */
public class GenerationJobNotFoundException extends RuntimeException {
    public GenerationJobNotFoundException(UUID id) {
        super("Génération introuvable : " + id);
    }
}
