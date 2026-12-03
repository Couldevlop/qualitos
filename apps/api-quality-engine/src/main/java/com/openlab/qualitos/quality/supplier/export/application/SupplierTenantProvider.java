package com.openlab.qualitos.quality.supplier.export.application;

import java.util.UUID;

/**
 * Le client courant, lu du jeton validé.
 *
 * <p>Un PORT, et non un appel statique à un contexte : c'est ce qui rend le
 * service vérifiable sans contexte de sécurité (§18.3 #2). Et le client ne se
 * lit jamais du corps d'une requête (§18.2 #2).
 */
public interface SupplierTenantProvider {

    UUID requireTenantId();
}
