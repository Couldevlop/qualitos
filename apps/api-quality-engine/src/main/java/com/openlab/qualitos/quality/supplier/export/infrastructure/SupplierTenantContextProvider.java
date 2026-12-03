package com.openlab.qualitos.quality.supplier.export.infrastructure;

import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.supplier.export.application.SupplierTenantProvider;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Le client courant, lu du contexte que le filtre d'authentification a posé.
 *
 * <p>Le contexte statique est confiné ICI, dans l'infrastructure : l'absence de
 * client est une erreur, jamais un repli silencieux sur « tous les clients ».
 */
@Component("supplierNcExportTenantContextProvider")
public class SupplierTenantContextProvider implements SupplierTenantProvider {

    @Override
    public UUID requireTenantId() {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        return UUID.fromString(TenantContext.getTenantId());
    }
}
