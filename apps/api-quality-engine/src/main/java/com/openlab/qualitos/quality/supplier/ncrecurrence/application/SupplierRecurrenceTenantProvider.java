package com.openlab.qualitos.quality.supplier.ncrecurrence.application;

import java.util.UUID;

/** Port de contexte — le client, lu du jeton validé (§18.2 #2, §18.3 #2). */
public interface SupplierRecurrenceTenantProvider {

    UUID requireTenantId();
}
