package com.openlab.qualitos.core.delegation.domain;

import java.util.UUID;

/**
 * La session n'existe pas, ou elle n'est pas celle de l'appelant.
 *
 * <p>Les deux cas répondent pareil : dire « interdit » confirmerait que
 * l'identifiant existe chez un autre client ou pour un autre consultant.
 */
public class DelegatedSessionNotFoundException extends RuntimeException {

    public DelegatedSessionNotFoundException(UUID id) {
        super("Session déléguée introuvable : " + id);
    }
}
