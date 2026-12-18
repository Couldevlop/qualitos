package com.openlab.qualitos.quality.docs.sealed.application;

import java.time.Instant;
import java.util.UUID;

/**
 * Le cycle de vie de la GED : passer la version approuvée puis la publier, par la
 * publication ordinaire de la GED (version précédente rendue obsolète, version
 * courante, document en vigueur, prochaine revue).
 */
public interface GedLifecyclePort {

    void approveAndPublish(UUID documentId, UUID versionId, UUID approvedBy, Instant approvedAt);
}
