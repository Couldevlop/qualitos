package com.openlab.qualitos.core.delegation.domain;

import java.util.UUID;

/** La session est déjà terminée ou échue : on ne la ferme pas une seconde fois. */
public class DelegatedSessionEndedException extends RuntimeException {

    public DelegatedSessionEndedException(UUID id) {
        super("Cette session déléguée est déjà terminée : " + id);
    }
}
