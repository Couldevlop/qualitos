package com.openlab.qualitos.quality.procedure.application;

import java.util.Map;
import java.util.UUID;

/**
 * Le fil de fond des générations par l'IA. La demande rend la main tout de suite ;
 * le travail (sources, filtrage, modèle, enregistrement) s'exécute ici, borné pour
 * tous et par client : un client qui sature ses places n'en prend pas aux autres.
 *
 * <p>Le fil de fond n'hérite d'aucun contexte : la réalisation pose le client et
 * l'acteur de la demande pour la durée du travail, puis les retire.
 */
public interface GenerationExecutor {

    /** La réponse du fil de fond à une demande. */
    enum Admission {
        /** Le travail est confié. */
        ACCEPTED,
        /** Le client occupe déjà toutes ses places : rien n'est lancé. */
        TENANT_BUSY,
        /** Toutes les places sont prises : rien n'est lancé. */
        FULL
    }

    /** Confie {@code work} au fil de fond, si le client et le fil ont une place. */
    Admission submit(UUID tenantId, UUID jobId, Runnable work);

    /** Abandonne une tâche en file ou en cours : sa place est rendue. Sans effet si elle est finie. */
    void cancel(UUID jobId);

    /** Les tâches acceptées par cette instance et pas encore terminées, chacune avec son client. */
    Map<UUID, UUID> inFlight();
}
