package com.openlab.qualitos.quality.offboarding.infrastructure;

import com.openlab.qualitos.quality.offboarding.application.OffboardingPorts;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Le sujet du jeton de la requête en cours : l'éditeur qui agit. */
public class JwtActorProvider implements OffboardingPorts.ActorProvider {

    @Override
    public String currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwt && jwt.getToken().getSubject() != null) {
            return jwt.getToken().getSubject();
        }
        throw new IllegalStateException("aucun acteur authentifié pour une opération de fin de contrat");
    }
}
