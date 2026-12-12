package com.openlab.qualitos.core.partnerbranding.domain;

import java.util.Optional;
import java.util.UUID;

/** Port de lecture des cabinets. */
public interface PartnerFirmDirectory {

    Optional<FirmFacts> firm(UUID firmId);
}
