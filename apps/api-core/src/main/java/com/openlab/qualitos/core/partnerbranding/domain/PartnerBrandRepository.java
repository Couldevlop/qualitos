package com.openlab.qualitos.core.partnerbranding.domain;

import java.util.Optional;
import java.util.UUID;

/** Port de persistance de la marque d'un cabinet. */
public interface PartnerBrandRepository {

    Optional<PartnerBrand> findByFirm(UUID firmId);

    void save(PartnerBrand brand);
}
