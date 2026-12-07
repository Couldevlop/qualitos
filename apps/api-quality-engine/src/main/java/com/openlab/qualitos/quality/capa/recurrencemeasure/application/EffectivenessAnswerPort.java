package com.openlab.qualitos.quality.capa.recurrencemeasure.application;

import java.util.UUID;

/**
 * Écrit le verdict d'efficacité — SANS second chemin d'écriture.
 *
 * <p>Le tableau de mesure ne tient pas son propre registre de verdicts : il
 * passe par celui qui existe, celui de la fenêtre « Évaluations ». La
 * spécification l'exige en toutes lettres — « l'efficacité dans la fenêtre
 * Evaluations devient Ineffective » — et deux écritures auraient fait deux
 * réponses à une seule question, dont une fausse.
 */
public interface EffectivenessAnswerPort {

    void answer(UUID capaId, boolean effective, String observed);
}
