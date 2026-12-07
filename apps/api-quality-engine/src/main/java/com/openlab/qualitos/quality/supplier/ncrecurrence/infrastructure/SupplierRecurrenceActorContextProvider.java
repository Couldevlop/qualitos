package com.openlab.qualitos.quality.supplier.ncrecurrence.infrastructure;

import com.openlab.qualitos.quality.common.CurrentUser;
import com.openlab.qualitos.quality.supplier.ncrecurrence.application.SupplierRecurrenceActorProvider;

import java.util.UUID;

/**
 * Qui agit, lu du jeton validé — jamais du corps de la requête (§18.2 #2).
 *
 * <p>L'acteur peut manquer : un appel de service à service n'en porte pas. La
 * ligne reste alors sans nom, ce qui est honnête, plutôt que d'en inventer un.
 */
public class SupplierRecurrenceActorContextProvider implements SupplierRecurrenceActorProvider {

    @Override
    public UUID currentUserId() {
        return CurrentUser.userId().orElse(null);
    }

    @Override
    public String currentUserName() {
        return CurrentUser.displayName().orElse(null);
    }
}
