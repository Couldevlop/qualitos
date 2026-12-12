package com.openlab.qualitos.core.partnerbranding.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Le rapport qu'un consultant établit en session déléguée : chez quel client,
 * sous quel accord, pour quel cabinet.
 *
 * <p>Ces trois valeurs viennent de la session revérifiée (ADR 0158 §4), jamais
 * de la requête : c'est ce qui empêche un cabinet de faire imprimer sa marque
 * chez un client qui ne l'a pas accordé.
 */
public record DelegatedReport(UUID tenantId, UUID engagementId, UUID firmId) {

    public DelegatedReport {
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(engagementId, "engagementId");
        Objects.requireNonNull(firmId, "firmId");
    }
}
