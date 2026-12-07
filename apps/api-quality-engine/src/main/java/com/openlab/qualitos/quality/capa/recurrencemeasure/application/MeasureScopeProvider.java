package com.openlab.qualitos.quality.capa.recurrencemeasure.application;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;

/**
 * Ce que le lecteur a le droit de voir des écarts du client (ADR 0081).
 *
 * <p>LA MESURE PAR RÉCIDIVE EST UN CHEMIN DÉTOURNÉ vers les mêmes écarts : elle
 * cite la référence et le titre de l'écart d'origine, puis ceux de chaque écart
 * récidivant. Sans le droit de « voir toutes les NC », on ne voit que celles
 * qu'on a déclarées — et un tableau de synthèse qui les nomme quand même
 * contournerait la restriction aussi sûrement que la fiche elle-même.
 *
 * <p>La portée réutilise {@link ReaderScope}, seule définition de la règle dans
 * l'application : la redire ici ferait deux règles pour une question, et elles
 * divergeraient au premier changement de droit.
 */
public interface MeasureScopeProvider {

    ReaderScope current();
}
