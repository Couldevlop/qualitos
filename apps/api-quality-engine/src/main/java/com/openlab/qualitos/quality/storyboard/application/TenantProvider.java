package com.openlab.qualitos.quality.storyboard.application;

import java.util.UUID;

/** Le client de la requête, tiré du jeton validé, jamais du corps (règle 18.2 #2). */
public interface TenantProvider {
    UUID requireTenantId();
}
