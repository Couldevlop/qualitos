package com.openlab.qualitos.core.partnerbranding.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Port de persistance du consentement d'un client, accord par accord.
 *
 * <p>Rend l'accord même quand le client ne s'est pas prononcé : il est alors
 * {@link EngagementCoBranding#undecided indécis}, donc non.
 */
public interface EngagementCoBrandingRepository {

    Optional<EngagementCoBranding> find(UUID engagementId);

    /** Les accords d'un client, chacun avec son consentement. */
    List<EngagementCoBranding> ofTenant(UUID tenantId);

    void save(EngagementCoBranding decision);
}
