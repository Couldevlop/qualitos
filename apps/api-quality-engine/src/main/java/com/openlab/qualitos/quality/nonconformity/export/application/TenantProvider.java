package com.openlab.qualitos.quality.nonconformity.export.application;

import java.util.UUID;

/** Le client courant, par un port : le domaine ne lit rien en statique (§18.3 #2). */
public interface TenantProvider {

    UUID requireTenantId();
}
