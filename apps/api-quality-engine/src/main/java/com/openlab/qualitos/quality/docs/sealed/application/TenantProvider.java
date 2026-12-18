package com.openlab.qualitos.quality.docs.sealed.application;

import java.util.UUID;

/** Le client du jeton validé, jamais du corps (§18.2 #2). */
public interface TenantProvider {

    UUID requireTenantId();
}
