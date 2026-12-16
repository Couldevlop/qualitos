package com.openlab.qualitos.core.offboarding.domain;

import java.util.Optional;
import java.util.UUID;

/** Port de persistance des fins de contrat : une par client. */
public interface OffboardingRepository {

    Offboarding save(Offboarding offboarding);

    Optional<Offboarding> findByTenant(UUID tenantId);
}
