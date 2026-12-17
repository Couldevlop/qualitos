package com.openlab.qualitos.iot.offboarding.web;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Exige la preuve d'un second facteur dans le jeton : revendication {@code acr}
 * (palier atteint) ou {@code amr} (méthodes employées). Reprise de
 * {@code StepUpGuard} et {@code StepUpAuthentication} du moteur qualité, qui ne
 * publie pas ce contrôle dans une bibliothèque partagée.
 *
 * <p>Le hub ne se fie ni à l'ingress, qui ne lui route pas
 * {@code /api/v1/platform}, ni au contrôle d'api-core qui lui relaie le jeton :
 * il refait le sien. Le contrôle est <b>fail-closed</b> : sans revendication
 * lisible, il répond non.
 */
@Component
public class StepUpGuard {

    static final String ACR_CLAIM = "acr";
    static final String AMR_CLAIM = "amr";

    private final StepUpProperties properties;

    public StepUpGuard(StepUpProperties properties) {
        this.properties = properties;
    }

    /**
     * @param action ce que l'éditeur tentait de faire, repris dans le message d'erreur.
     * @throws StepUpRequiredException si le jeton ne porte aucune preuve de second facteur.
     */
    public void require(String action) {
        if (!satisfied()) {
            throw new StepUpRequiredException(action);
        }
    }

    boolean satisfied() {
        if (!properties.isEnforced()) {
            return true;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth instanceof JwtAuthenticationToken token)) {
            return false;
        }
        Jwt jwt = token.getToken();
        return acrAccepted(jwt) || amrAccepted(jwt);
    }

    private boolean acrAccepted(Jwt jwt) {
        Object raw = jwt.getClaim(ACR_CLAIM);
        return raw != null && contains(properties.getAcceptedAcr(), String.valueOf(raw));
    }

    /** {@code amr} est un tableau (RFC 8176), mais certains émetteurs sérialisent une valeur unique en chaîne. */
    private boolean amrAccepted(Jwt jwt) {
        Object raw = jwt.getClaim(AMR_CLAIM);
        if (raw == null) {
            return false;
        }
        List<?> methods = raw instanceof List<?> list ? list : List.of(raw);
        return methods.stream()
                .filter(Objects::nonNull)
                .anyMatch(method -> contains(properties.getAcceptedAmr(), String.valueOf(method)));
    }

    /** Comparaison insensible à la casse et aux espaces : un realm se configure à la main. */
    private static boolean contains(List<String> accepted, String value) {
        String needle = value.trim().toLowerCase(Locale.ROOT);
        return accepted != null && accepted.stream()
                .filter(Objects::nonNull)
                .anyMatch(candidate -> candidate.trim().toLowerCase(Locale.ROOT).equals(needle));
    }
}
