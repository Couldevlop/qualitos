package com.openlab.qualitos.quality.nonconformity.recurrence.infrastructure;

import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.nonconformity.recurrence.application.RecurrenceTenantProvider;

import java.util.UUID;

/**
 * Le client courant, lu du contexte que le filtre d'authentification a posé.
 *
 * <p>Le contexte statique est confiné ICI : l'absence de client est une erreur,
 * jamais un repli silencieux sur « tous les clients ».
 */
public class RecurrenceTenantContextProvider implements RecurrenceTenantProvider {

    @Override
    public UUID requireTenantId() {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        return UUID.fromString(TenantContext.getTenantId());
    }
}
