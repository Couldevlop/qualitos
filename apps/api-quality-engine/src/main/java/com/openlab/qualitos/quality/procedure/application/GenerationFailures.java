package com.openlab.qualitos.quality.procedure.application;

import com.openlab.qualitos.quality.procedure.domain.GenerationFailure;

/**
 * Traduit l'échec d'une génération de fond dans le refus qu'aurait rendu l'appel
 * synchrone : même type de problème, même statut, même message. Une exception
 * imprévue reçoit un type générique et un message fixe, jamais son message interne.
 */
public interface GenerationFailures {

    GenerationFailure describe(RuntimeException failure);
}
