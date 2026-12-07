package com.openlab.qualitos.quality.supplier.ncrecurrence.infrastructure;

import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.supplier.ncrecurrence.application.SupplierRecurrenceTenantProvider;

import java.util.UUID;

/** Le client, lu du contexte alimenté par le jeton validé (§18.2 #2). */
public class SupplierRecurrenceTenantContextProvider implements SupplierRecurrenceTenantProvider {

    @Override
    public UUID requireTenantId() {
        String brut = TenantContext.getTenantId();
        if (brut == null || brut.isBlank()) {
            throw new MissingTenantContextException();
        }
        return UUID.fromString(brut);
    }
}
