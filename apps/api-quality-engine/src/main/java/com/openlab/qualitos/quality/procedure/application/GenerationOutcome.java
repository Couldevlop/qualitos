package com.openlab.qualitos.quality.procedure.application;

import com.openlab.qualitos.quality.procedure.domain.GenerationJob;
import com.openlab.qualitos.quality.procedure.domain.Procedure;

/**
 * Ce que rend une demande de génération : la procédure elle-même quand le modèle
 * local l'a rédigée sur-le-champ, ou la tâche de fond quand l'IA la rédige.
 */
public sealed interface GenerationOutcome {

    /** Le modèle local : la procédure est créée. */
    record Drafted(Procedure procedure) implements GenerationOutcome {
    }

    /** L'IA : la rédaction est lancée en arrière-plan ; son état se lit par la tâche. */
    record Started(GenerationJob job) implements GenerationOutcome {
    }
}
