package com.openlab.qualitos.quality.procedure.application;

import java.util.function.Supplier;

/**
 * La transaction d'écriture, ouverte par le service lui-même là où un geste appelle
 * l'IA : la rédaction, la réécriture et l'ajout d'une section durent le temps d'une
 * réponse de modèle (jusqu'à plusieurs minutes), et une connexion à la base tenue
 * pendant ce temps épuiserait le pool. L'appel à l'IA se fait donc hors transaction ;
 * seule l'écriture (enregistrement et journal, ensemble) en ouvre une, courte.
 */
public interface ProcedureTransactions {

    /** Exécute {@code work} dans une transaction d'écriture : tout est validé, ou rien. */
    <T> T write(Supplier<T> work);
}
