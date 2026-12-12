package com.openlab.qualitos.core.delegation.domain;

import java.util.Optional;
import java.util.UUID;

/**
 * Une session déléguée ne s'ouvre pas, ou une requête déléguée ne passe pas.
 *
 * <p>Elle porte sa raison, en clair : « votre mission s'est terminée » et « ce
 * client vous a accordé la lecture » appellent deux gestes différents. Elle
 * porte aussi, quand on le connaît de façon sûre, le client concerné : le
 * moteur consigne alors le refus dans la piste d'audit de ce client.
 */
public class DelegationRefusedException extends RuntimeException {

    private final transient UUID tenantId;

    public DelegationRefusedException(String reason) {
        this(reason, null);
    }

    public DelegationRefusedException(String reason, UUID tenantId) {
        super(reason);
        this.tenantId = tenantId;
    }

    /** Le client, si le refus porte sur une session dont la signature a été vérifiée. */
    public Optional<UUID> tenantId() {
        return Optional.ofNullable(tenantId);
    }
}
