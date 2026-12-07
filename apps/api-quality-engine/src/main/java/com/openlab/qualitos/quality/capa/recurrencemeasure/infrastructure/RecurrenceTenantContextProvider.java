package com.openlab.qualitos.quality.capa.recurrencemeasure.infrastructure;

import com.openlab.qualitos.quality.capa.recurrencemeasure.application.RecurrenceTenantProvider;
import com.openlab.qualitos.quality.common.TenantContext;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Le client courant, lu du contexte — et nulle part ailleurs (§18.2 #2). */
@Component
public class RecurrenceTenantContextProvider implements RecurrenceTenantProvider {

    @Override
    public UUID currentTenantId() {
        String id = TenantContext.getTenantId();
        if (id == null) {
            throw new IllegalStateException("Aucun client dans le contexte");
        }
        return UUID.fromString(id);
    }
}
