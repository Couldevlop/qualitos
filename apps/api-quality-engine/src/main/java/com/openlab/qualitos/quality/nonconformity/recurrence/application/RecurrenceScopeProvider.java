package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import com.openlab.qualitos.quality.nonconformity.recurrence.domain.ReaderScope;

/**
 * Port de contexte — ce que le lecteur courant a le droit de voir (§18.3 #2).
 *
 * <p>Le domaine ne lit rien en statique : la portée ENTRE, comme le client et
 * l'acteur. C'est ce qui rend la règle vérifiable sans contexte de sécurité.
 */
public interface RecurrenceScopeProvider {

    ReaderScope current();
}
