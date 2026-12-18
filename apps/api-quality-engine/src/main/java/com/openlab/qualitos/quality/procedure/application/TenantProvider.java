package com.openlab.qualitos.quality.procedure.application;

import java.util.UUID;

/** Le client courant, lu du jeton validé — jamais du corps de requête (§18.2 #2). */
public interface TenantProvider {
    UUID requireTenantId();
}
