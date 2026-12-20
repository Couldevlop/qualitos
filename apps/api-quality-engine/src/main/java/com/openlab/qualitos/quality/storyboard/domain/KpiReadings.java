package com.openlab.qualitos.quality.storyboard.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Les trois questions que le storyboard pose au module KPI. Chacune porte le
 * client : l'adaptateur le met dans la requête elle-même, et un indicateur d'un
 * autre client n'existe pas.
 */
public interface KpiReadings {

    /** Vide si l'indicateur est inconnu ou appartient à un autre client. */
    Optional<TrackedKpi> find(UUID tenantId, UUID kpiId);

    /** Les relevés dont la période commence dans [from, to). */
    List<KpiReading> startingBetween(UUID tenantId, UUID kpiId, Instant from, Instant to);

    /** Le début du dernier relevé commencé avant {@code before}, s'il y en a un. */
    Optional<Instant> latestStartBefore(UUID tenantId, UUID kpiId, Instant before);
}
