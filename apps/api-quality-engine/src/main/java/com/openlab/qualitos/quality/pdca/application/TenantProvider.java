package com.openlab.qualitos.quality.pdca.application;

import java.util.UUID;

/** Le client courant, lu du jeton — jamais d'une requête (§18.2 #2). */
public interface TenantProvider {

    UUID requireTenantId();
}
