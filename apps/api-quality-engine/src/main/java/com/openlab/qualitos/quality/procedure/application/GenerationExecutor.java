package com.openlab.qualitos.quality.procedure.application;

import java.util.Map;
import java.util.UUID;

/**
 * Le fil de fond des générations par l'IA. La demande rend la main tout de suite ;
 * le travail (sources, filtrage, modèle, enregistrement) s'exécute ici, borné.
 *
 * <p>Le fil de fond n'hérite d'aucun contexte : la réalisation pose le client et
 * l'acteur de la demande pour la durée du travail, puis les retire.
 */
public interface GenerationExecutor {

    /**
     * Confie {@code work} au fil de fond.
     *
     * @return faux si la file est pleine : rien n'est lancé
     */
    boolean submit(UUID tenantId, UUID jobId, Runnable work);

    /** Les tâches acceptées par cette instance et pas encore terminées, chacune avec son client. */
    Map<UUID, UUID> inFlight();
}
