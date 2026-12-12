package com.openlab.qualitos.core.delegation.domain;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * L'accès qu'un accord en vigueur ouvre à un consultant, tel qu'il a été vérifié
 * à l'ouverture d'une session.
 *
 * <p>Les noms sont figés ici : l'annuaire du client ne connaît pas le consultant,
 * et la piste d'audit doit dire qui a agi ce jour-là, pas ce que la fiche dira
 * dans un an.
 *
 * @param endsOn le dernier jour de l'accord ; nul pour une session relue en base,
 *               dont l'échéance est déjà calculée
 */
public record AccessGrant(
        UUID engagementId,
        UUID tenantId,
        String tenantName,
        UUID firmId,
        String firmName,
        DelegateKind kind,
        UUID consultantId,
        UUID accountId,
        String consultantName,
        DelegationScope scope,
        LocalDate endsOn) {

    public AccessGrant {
        Objects.requireNonNull(engagementId, "engagementId");
        Objects.requireNonNull(tenantId, "tenantId");
        Objects.requireNonNull(firmId, "firmId");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(consultantId, "consultantId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(scope, "scope");
    }
}
