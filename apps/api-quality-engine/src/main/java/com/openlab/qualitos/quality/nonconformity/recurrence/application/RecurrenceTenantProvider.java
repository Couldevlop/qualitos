package com.openlab.qualitos.quality.nonconformity.recurrence.application;

import java.util.UUID;

/**
 * Port de contexte — le client courant.
 *
 * <p>Le domaine et l'application ne lisent rien en statique (§18.3 #2) : le
 * client ENTRE, ce qui rend les règles testables sans contexte de sécurité.
 */
public interface RecurrenceTenantProvider {
    UUID requireTenantId();
}
