package com.openlab.qualitos.core.partnerbranding.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Ce que la marque d'un rapport a besoin de savoir d'un cabinet.
 *
 * @param publisher vrai pour l'équipe de l'éditeur (ADR 0158 §7) : elle n'est pas
 *                  un cabinet, et ne signe pas les rapports d'un client de sa marque
 */
public record FirmFacts(UUID id, String name, boolean publisher, boolean active) {

    public FirmFacts {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
    }
}
