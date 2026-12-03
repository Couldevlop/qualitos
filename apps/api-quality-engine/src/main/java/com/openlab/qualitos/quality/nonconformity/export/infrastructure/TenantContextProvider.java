package com.openlab.qualitos.quality.nonconformity.export.infrastructure;

import com.openlab.qualitos.quality.common.MissingTenantContextException;
import com.openlab.qualitos.quality.common.TenantContext;
import com.openlab.qualitos.quality.nonconformity.export.application.TenantProvider;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Le client courant, lu du contexte de la requête.
 *
 * <p>La lecture statique est CONFINÉE ICI : l'application la reçoit par un port
 * et se teste donc sans contexte de sécurité (§18.3 #2).
 *
 * <p>Le client vient du jeton validé, jamais du corps de la requête (§18.2 #2) :
 * sans contexte, on refuse plutôt que de prendre un défaut — un export sans
 * client serait un export de tout le monde.
 */
@Component("ncExportTenantContextProvider")
public class TenantContextProvider implements TenantProvider {

    @Override
    public UUID requireTenantId() {
        if (!TenantContext.hasTenant()) {
            throw new MissingTenantContextException();
        }
        return UUID.fromString(TenantContext.getTenantId());
    }
}
