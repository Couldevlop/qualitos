package com.openlab.qualitos.core.offboarding.infrastructure;

import com.openlab.qualitos.core.offboarding.application.RemoteServiceException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Le jeton de l'éditeur, déjà validé par la chaîne de filtres, propagé aux
 * services appelés : ils journalisent son auteur et refont leur propre
 * contrôle de rôle et de second facteur (motif de
 * {@code QualityEngineActivationAdapter}).
 */
final class BearerToken {

    private BearerToken() {
    }

    static String current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwt) {
            return jwt.getToken().getTokenValue();
        }
        throw new RemoteServiceException("aucun jeton JWT à propager pour une opération de fin de contrat");
    }

    static String requireBaseUrl(String baseUrl, String property) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new RemoteServiceException(property + " n'est pas configuré : la fin de contrat ne peut pas "
                    + "atteindre ce service, et ne prétend pas l'avoir fait");
        }
        return baseUrl.trim();
    }
}
