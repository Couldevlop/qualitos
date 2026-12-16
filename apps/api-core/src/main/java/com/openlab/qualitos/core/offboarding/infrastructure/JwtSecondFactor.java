package com.openlab.qualitos.core.offboarding.infrastructure;

import com.openlab.qualitos.core.offboarding.application.OffboardingPorts;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * La preuve d'un second facteur dans le jeton : revendication {@code acr}
 * (palier) ou {@code amr} (méthodes), avec les mêmes valeurs acceptées et les
 * mêmes clés de configuration ({@code qualitos.security.step-up.*}) que
 * {@code StepUpAuthentication} du moteur qualité, dont c'est la reprise : le
 * moteur ne publie pas ce contrôle dans une bibliothèque partagée.
 */
public class JwtSecondFactor implements OffboardingPorts.SecondFactor {

    private final boolean enforced;
    private final List<String> acceptedAcr;
    private final List<String> acceptedAmr;

    public JwtSecondFactor(boolean enforced, List<String> acceptedAcr, List<String> acceptedAmr) {
        this.enforced = enforced;
        this.acceptedAcr = List.copyOf(acceptedAcr);
        this.acceptedAmr = List.copyOf(acceptedAmr);
    }

    @Override
    public boolean presented() {
        if (!enforced) {
            return true;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth instanceof JwtAuthenticationToken token)) {
            return false;
        }
        Jwt jwt = token.getToken();
        Object acr = jwt.getClaim("acr");
        if (acr != null && contains(acceptedAcr, String.valueOf(acr))) {
            return true;
        }
        Object amr = jwt.getClaim("amr");
        if (amr == null) {
            return false;
        }
        List<?> methods = amr instanceof List<?> list ? list : List.of(amr);
        return methods.stream().filter(Objects::nonNull).anyMatch(m -> contains(acceptedAmr, String.valueOf(m)));
    }

    private static boolean contains(List<String> accepted, String value) {
        String needle = value.trim().toLowerCase(Locale.ROOT);
        return accepted.stream().filter(Objects::nonNull)
                .anyMatch(candidate -> candidate.trim().toLowerCase(Locale.ROOT).equals(needle));
    }
}
