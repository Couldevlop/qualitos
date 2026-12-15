package com.openlab.qualitos.quality.offboarding.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port de persistance des travaux de fin de contrat. */
public interface OffboardingJobRepository {

    OffboardingJob save(OffboardingJob job);

    /** Le dernier travail de ce genre pour ce client, s'il y en a un. */
    Optional<OffboardingJob> findLatest(UUID targetTenantId, OffboardingJob.Kind kind);

    List<OffboardingJob> findRunning();
}
